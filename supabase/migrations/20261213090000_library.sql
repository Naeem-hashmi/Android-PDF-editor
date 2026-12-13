create schema library;
revoke all on schema library from public, anon, authenticated;
create extension if not exists pg_trgm with schema extensions;

create function library.norm(t text) returns text language sql immutable strict
set search_path = '' as $$
 select trim(regexp_replace(translate(lower(t),'يكـًٌٍَُِّْ','یک'),'[[:space:][:punct:]،۔؟]+',' ','g'))
$$;

create table library.books (
 id uuid primary key default gen_random_uuid(),
 owner_id uuid references auth.users on delete set null,
 metadata jsonb not null,
 pages jsonb not null,
 hashes jsonb not null,
 fingerprint bytea not null,
 sequences bigint[] not null,
 signature bigint[] not null,
 state text not null check(state in ('published','pending','rejected','suspended','removed')),
 reason text, match_id uuid references library.books,
 created timestamptz default now() not null
);
create index books_owner on library.books(owner_id,created);
create index books_state on library.books(state,created);
create index books_fp on library.books(fingerprint);
create table library.ratings (
 book uuid references library.books on delete cascade,
 reader uuid references auth.users on delete cascade,
 quality int not null check(quality between 1 and 5),
 authenticity int not null check(authenticity between 1 and 5),
 changed timestamptz default now(),
 primary key(book,reader)
);
create index ratings_reader on library.ratings(reader,changed);
create table library.events (
 actor uuid references auth.users on delete set null, book uuid references library.books,
 action text not null, detail text, created timestamptz default now()
);
create index events_actor on library.events(actor,created);
create index events_book on library.events(book);
create table library.settings(singleton boolean primary key check(singleton),daily_limit int not null check(daily_limit between 1 and 100));
insert into library.settings values(true,3);
alter table library.books enable row level security;
alter table library.events enable row level security;
alter table library.ratings enable row level security;
alter table library.settings enable row level security;

-- Only server-issued Google sessions. Administrator status comes from protected app_metadata.
create function library.actor() returns uuid language plpgsql stable set search_path='' as $$
begin
 if auth.uid() is null or (auth.jwt()->'app_metadata'->>'provider') is distinct from 'google'
 or not exists(select 1 from auth.users where id=auth.uid() and email_confirmed_at is not null
 and (banned_until is null or banned_until<now())) then raise exception 'Google sign-in required'; end if;
 return auth.uid();
end $$;

create function library.admin() returns boolean language sql stable set search_path='' as $$
 select exists(select from auth.users where id=auth.uid() and raw_app_meta_data->>'library_admin'='true')
$$;

-- Three-word shingles retain order. Compare containment against the shorter work.
create function library.shingles(body text) returns bigint[] language sql immutable set search_path='' as $$
 with words as (select string_to_array(body,' ') w)
 select array_agg(distinct hashtextextended(array_to_string(w[i:i+2],' '),0))
 from words, lateral generate_series(1,greatest(1,cardinality(w)-2)) i
$$;

create function public.publish_book(meta jsonb, content jsonb, blank_pages int[] default '{}', justification text default '')
returns text language plpgsql security definer set search_path='' as $$
declare
 actor_id uuid := library.actor();
 body text; fp bytea; seq bigint[]; sig bigint[]; matched uuid; new_id uuid; result text;
begin
 if jsonb_typeof(meta) is distinct from 'object' or length(meta::text)>12000
 or meta - array['title','author','publisher','year','edition','isbn','translator','language','category','description','keywords'] <> '{}'
 or nullif(library.norm(meta->>'title'),'') is null or nullif(library.norm(meta->>'author'),'') is null
 or exists(select from jsonb_each(meta) where jsonb_typeof(value)<>'string')
 or jsonb_typeof(content) is distinct from 'array' or jsonb_array_length(content) not between 1 and 5000
 or octet_length(content::text)>8000000 or length(justification)>1000 then raise exception 'Invalid book'; end if;
 if exists(select from jsonb_array_elements(content) with ordinality p(v,i)
 where jsonb_typeof(v)<>'string' or length(v#>>'{}')>100000
 or ((v#>>'{}') ~ '^[[:space:]]*$' and not coalesce(i=any(blank_pages),false))) then raise exception 'Check blank pages'; end if;
 perform pg_advisory_xact_lock(hashtextextended(actor_id::text,1));
 if (select count(*) from library.books where owner_id=actor_id and created>now()-interval '24 hours') >=
 (select daily_limit from library.settings) then raise exception 'Daily limit reached'; end if;
 select library.norm(string_agg(v,' ' order by i)) into body from jsonb_array_elements_text(content) with ordinality p(v,i);
 if body='' then raise exception 'Empty book'; end if;
 fp:=sha256(convert_to(body,'UTF8'));
 seq:=library.shingles(body);
 select array_agg(h order by seed) into sig from (
 select seed,min(hashtextextended(s::text,seed)) h from unnest(seq) s cross join generate_series(1,16) seed group by seed) m;
 -- Serialize final check and insert, including simultaneous uploads by different accounts.
 perform pg_advisory_xact_lock(72653109);
 select id into matched from library.books b where state in ('published','pending','suspended') and
 ((library.norm(metadata->>'title')=library.norm(meta->>'title') and library.norm(metadata->>'author')=library.norm(meta->>'author'))
 or fingerprint=fp or (b.signature && sig or b.sequences && seq) and
 (select count(*) from (select unnest(b.sequences) intersect select unnest(seq)) x) >=
 0.8*least(cardinality(b.sequences),cardinality(seq))) order by created limit 1;
 if matched is not null and nullif(trim(justification),'') is null then return 'reason_required'; end if;
 result:=case when matched is null then 'published' else 'pending' end;
 insert into library.books(owner_id,metadata,pages,hashes,fingerprint,sequences,signature,state,reason,match_id)
 select actor_id,meta,content,jsonb_agg(encode(sha256(convert_to(v,'UTF8')),'hex') order by i),fp,seq,sig,result,justification,matched
 from jsonb_array_elements_text(content) with ordinality p(v,i) returning id into new_id;
 insert into library.events values(actor_id,new_id,result,justification,now());
 return result;
end $$;

create function public.library_catalog(q text default '', mode text default 'public', skip int default 0, filters jsonb default '{}')
returns table(id uuid, metadata jsonb, page_count int, quality numeric, authenticity numeric, votes bigint, state text, reason text, match_id uuid)
language sql stable security definer set search_path='',extensions as $$
 with ranked as (
 select b.*, r.*, library.norm(concat_ws(' ',metadata->>'title',metadata->>'author')) title,
 library.norm(concat_ws(' ',metadata->>'keywords',metadata->>'description')) details
 from library.books b cross join lateral (
 select round(avg(quality),2) quality,round(avg(authenticity),2) authenticity,count(*) votes
 from library.ratings where book=b.id) r
 where (case mode when 'public' then state='published' when 'mine' then owner_id=auth.uid()
 when 'admin' then library.admin() and state<>'removed' else false end)
 and metadata @> (filters-'rating') and coalesce((r.quality+r.authenticity)/2,0)>=coalesce((filters->>'rating')::numeric,0)
 ), results as (select *,setweight(to_tsvector('simple',title),'A') || setweight(to_tsvector('simple',details),'B') doc,
 plainto_tsquery('simple',library.norm(q)) query from ranked)
 select id,metadata,jsonb_array_length(pages),quality,authenticity,votes,state,
 case when mode<>'public' then reason end,case when mode='admin' then match_id end
 from results where q='' or doc @@ query or title like '%'||library.norm(q)||'%' or word_similarity(library.norm(q),title)>0.5
 order by ts_rank(doc,query) desc, (coalesce((quality+authenticity)*votes/2,0)+15)/(votes+5) desc,created desc,id
 limit 30 offset greatest(0,skip)
$$;

create function public.library_page(book uuid, idx int) returns jsonb language sql stable security definer set search_path='' as $$
 select jsonb_build_object('text',pages->idx,'sha256',hashes->idx) from library.books
 where id=book and idx between 0 and jsonb_array_length(pages)-1 and
 (state='published' or owner_id=auth.uid() or library.admin())
$$;

create function public.library_action(book uuid, op text, detail text default '', quality_score int default null, authenticity_score int default null)
returns void language plpgsql security definer set search_path='' as $$
declare actor_id uuid:=library.actor(); b library.books;
begin
 perform pg_advisory_xact_lock(hashtextextended(actor_id::text,1));
 select * into strict b from library.books where id=book for update;
 if length(detail)>1000 or (select count(*) from library.events e where e.actor=actor_id and created>now()-interval '1 minute')>=30 then raise exception 'Activity limit'; end if;
 if op='rate' and b.state='published' and b.owner_id is distinct from actor_id then
 insert into library.ratings values(book,actor_id,quality_score,authenticity_score,now())
 on conflict on constraint ratings_pkey do update set quality=excluded.quality,authenticity=excluded.authenticity,changed=now();
 elsif op in ('report_book','report_user','copyright') and b.state='published' and length(trim(detail))>0 then null;
 elsif op='remove' and b.owner_id=actor_id then update library.books set state='removed' where id=book;
 elsif library.admin() then
 if op='limit' then update library.settings set daily_limit=detail::int;
 elsif (op='approve' and b.state='pending') or (op='restore' and b.state='suspended') then
 update library.books set state='published' where id=book;
 elsif op='reject' and b.state='pending' and length(trim(detail))>0 then update library.books set state='rejected',reason=detail where id=book;
 elsif op='suspend' and b.state='published' then update library.books set state='suspended' where id=book;
 else raise exception 'Invalid action'; end if;
 else raise exception 'Not permitted'; end if;
 insert into library.events values(actor_id,book,op,detail,now());
end $$;

revoke execute on function public.library_action, public.publish_book from public,anon;
grant execute on function public.library_action, public.publish_book to authenticated;
grant execute on function public.library_catalog, public.library_page to anon,authenticated;
