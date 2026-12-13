-- Admin addresses are provisioned separately per project, never by the application.
create table library.admin_accounts(email text primary key check (email=lower(email)));
create table library.restrictions(
 user_id uuid primary key references auth.users on delete cascade,
 reason text not null, created timestamptz not null default now()
);
alter table library.admin_accounts enable row level security;
alter table library.restrictions enable row level security;
revoke all on library.admin_accounts, library.restrictions from public,anon,authenticated;

alter table library.events add column id uuid primary key default gen_random_uuid(),
 add column resolution text;
alter table library.ratings add column review text not null default '',
 add column hidden boolean not null default false,
 add column id uuid unique not null default gen_random_uuid();

create or replace function library.admin() returns boolean language sql stable set search_path='' as $$
 select exists (
   select from auth.users u
   where u.id=auth.uid() and u.email_confirmed_at is not null
   and (u.banned_until is null or u.banned_until<now())
   and auth.jwt()->'app_metadata'->>'provider'='google'
   and not exists(select from library.restrictions where user_id=u.id)
   and (u.raw_app_meta_data->>'library_admin'='true' or
     (auth.jwt()->'amr' @> '[{"method":"oauth"}]' and exists(
       select from auth.identities i join library.admin_accounts a on a.email=lower(i.identity_data->>'email')
       where i.user_id=u.id and i.provider='google' and a.email=lower(u.email)
         and i.identity_data->>'email_verified'='true')))
 )
$$;

create function library.can_contribute() returns uuid language plpgsql stable set search_path='' as $$
declare me uuid:=library.actor();
begin
 if exists(select from library.restrictions where user_id=me) then
   raise exception 'Your library contributions are suspended. Contact support.';
 end if;
 return me;
end $$;

create function public.dashboard_rows(section text, search text default '', start_at int default 0)
returns jsonb language plpgsql stable security definer set search_path='' as $$
declare result jsonb; term text:='%'||left(trim(search),120)||'%';
begin
 if not library.admin() then raise exception 'Administrator required' using errcode='42501'; end if;
 if section='Users' then
   select jsonb_agg(t) into result from (
     select u.id, u.email label, (s.user_id is not null) flagged, s.reason detail,
       (select count(*) from library.books where owner_id=u.id and state<>'removed') books,
       (select count(*) from library.ratings where reader=u.id) reviews,
       (u.id=auth.uid() or coalesce(u.raw_app_meta_data->>'library_admin'='true',false)
        or exists(select from library.admin_accounts where email=lower(u.email))) protected
     from auth.users u left join library.restrictions s on s.user_id=u.id
     where u.email ilike term order by u.created_at desc,u.id limit 30 offset greatest(start_at,0)
   ) t;
 elsif section='Reports' then
   select jsonb_agg(t) into result from (
     select e.id,e.book,b.metadata->>'title' label,e.action kind,e.detail,e.resolution,
      (e.resolution is not null) flagged,u.email reporter,p.email publisher,e.created
     from library.events e join library.books b on b.id=e.book
     left join auth.users u on u.id=e.actor left join auth.users p on p.id=b.owner_id
     where e.action in ('report_book','report_user','copyright')
     and concat_ws(' ',e.detail,b.metadata->>'title',p.email,u.email,e.action) ilike term
     order by e.resolution is not null,e.created desc,e.id limit 30 offset greatest(start_at,0)
   ) t;
 elsif section='Reviews' then
   select jsonb_agg(t) into result from (
     select r.id,r.book,b.metadata->>'title' label,r.review detail,r.quality,r.authenticity,
       r.hidden flagged,u.email reviewer,r.changed
     from library.ratings r join library.books b on b.id=r.book join auth.users u on u.id=r.reader
     where concat_ws(' ',r.review,b.metadata->>'title',u.email) ilike term
     order by r.changed desc,r.id limit 30 offset greatest(start_at,0)
   ) t;
 else raise exception 'Unknown dashboard section'; end if;
 return coalesce(result,'[]');
end $$;

create function public.dashboard_action(target uuid, op text, note text)
returns void language plpgsql security definer set search_path='' as $$
declare item uuid; me uuid:=library.actor();
begin
 if not library.admin() then raise exception 'Administrator required' using errcode='42501'; end if;
 if note is null or length(trim(note)) not between 1 and 500 then raise exception 'Enter a reason (1–500 characters).'; end if;
 if op in ('suspend_user','restore_user') then
   perform pg_advisory_xact_lock(hashtextextended(target::text,1));
   perform 1 from auth.users u where u.id=target and u.id<>me
     and u.raw_app_meta_data->>'library_admin' is distinct from 'true'
     and not exists(select from library.admin_accounts where email=lower(u.email));
   if not found then raise exception 'Account unavailable or protected'; end if;
   if op='suspend_user' then insert into library.restrictions(user_id,reason) values(target,note) on conflict do nothing;
   else delete from library.restrictions where user_id=target; end if;
 elsif op in ('resolve','reopen') then
   update library.events set resolution=case when op='resolve' then note end
   where id=target and action in ('report_book','report_user','copyright')
    and (resolution is null)=(op='resolve') returning book into item;
 elsif op in ('hide_review','restore_review') then
   update library.ratings set hidden=(op='hide_review') where id=target and hidden<>(op='hide_review') returning book into item;
 else raise exception 'Invalid action'; end if;
 if not found then raise exception 'Already changed. Refresh the dashboard.'; end if;
 insert into library.events(actor,book,action,detail) values(me,item,op,target::text||' '||note);
end $$;
revoke execute on function public.dashboard_rows,public.dashboard_action from public,anon;
grant execute on function public.dashboard_rows,public.dashboard_action to authenticated;

create or replace function public.publish_book(meta jsonb, content jsonb, blank_pages int[] default '{}', justification text default '')
returns text language plpgsql security definer set search_path='' as $$
declare
 actor_id uuid := library.can_contribute();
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

create or replace function public.library_action(book uuid, op text, detail text default '', quality_score int default null, authenticity_score int default null)
returns void language plpgsql security definer set search_path='' as $$
declare actor_id uuid:=library.actor(); b library.books;
begin
 perform pg_advisory_xact_lock(hashtextextended(actor_id::text,1));
 select * into strict b from library.books where id=book for update;
 if length(detail)>1000 or (select count(*) from library.events e where e.actor=actor_id and created>now()-interval '1 minute')>=30 then raise exception 'Activity limit'; end if;
 if op='rate' and b.state='published' and b.owner_id is distinct from actor_id then
 perform library.can_contribute();
 insert into library.ratings(book,reader,quality,authenticity,changed,review) values(book,actor_id,quality_score,authenticity_score,now(),coalesce(detail,''))
 on conflict on constraint ratings_pkey do update set quality=excluded.quality,authenticity=excluded.authenticity,review=excluded.review,changed=now();
 elsif op in ('report_book','report_user','copyright') and b.state='published' and length(trim(detail))>0 then perform library.can_contribute();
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
create or replace function public.library_catalog(q text default '', mode text default 'public', skip int default 0, filters jsonb default '{}')
returns table(id uuid, metadata jsonb, page_count int, quality numeric, authenticity numeric, votes bigint, state text, reason text, match_id uuid)
language sql stable security definer set search_path='',extensions as $$
 with ranked as (
 select b.*, r.*, library.norm(concat_ws(' ',metadata->>'title',metadata->>'author')) title,
 library.norm(concat_ws(' ',metadata->>'keywords',metadata->>'description')) details
 from library.books b cross join lateral (
 select round(avg(quality),2) quality,round(avg(authenticity),2) authenticity,count(*) votes
 from library.ratings where not hidden and book=b.id) r
 where (case mode when 'public' then state='published' and not exists(select from library.blocks where reader=auth.uid() and publisher=b.owner_id) when 'blocked' then state='published' and exists(select from library.blocks where reader=auth.uid() and publisher=b.owner_id) when 'mine' then owner_id=auth.uid()
 when 'admin' then library.admin() and state<>'removed' else false end)
 and (not (filters ? 'id') or b.id::text=filters->>'id') and (not (filters ? 'state') or state=filters->>'state') and metadata @> (filters-'rating'-'id'-'state') and coalesce((r.quality+r.authenticity)/2,0)>=coalesce((filters->>'rating')::numeric,0)
 ), results as (select *,setweight(to_tsvector('simple',title),'A') || setweight(to_tsvector('simple',details),'B') doc,
 plainto_tsquery('simple',library.norm(q)) query from ranked)
 select id,metadata,jsonb_array_length(pages),quality,authenticity,votes,state,
 case when mode in ('mine','admin') then reason end,case when mode='admin' then match_id end
 from results where q='' or doc @@ query or title like '%'||library.norm(q)||'%' or word_similarity(library.norm(q),title)>0.5
 order by ts_rank(doc,query) desc, (coalesce((quality+authenticity)*votes/2,0)+15)/(votes+5) desc,created desc,id
 limit 30 offset greatest(0,skip)
$$;
