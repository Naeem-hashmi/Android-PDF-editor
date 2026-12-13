create table library.blocks (
 reader uuid references auth.users on delete cascade,
 publisher uuid references auth.users on delete cascade,
 primary key(reader,publisher), check(reader<>publisher)
);
create index blocked_publisher on library.blocks(publisher);
alter table library.blocks enable row level security;

create function public.library_block(book uuid, blocked boolean) returns void
language plpgsql security definer set search_path='' as $$
declare reader_id uuid:=library.actor(); publisher_id uuid;
begin
 select owner_id into strict publisher_id from library.books where id=book and state='published';
 if blocked then
 insert into library.blocks values(reader_id,publisher_id) on conflict do nothing;
 else delete from library.blocks where reader=reader_id and publisher=publisher_id; end if;
end $$;

create function public.library_is_admin() returns boolean language sql stable security definer set search_path='' as $$
 select library.actor() is not null and library.admin()
$$;

create function public.library_delete_account() returns void language plpgsql security definer set search_path='' as $$
declare me uuid:=library.actor();
begin
 perform pg_advisory_xact_lock(hashtextextended(me::text,1));
 update library.books set match_id=null where match_id in (select id from library.books where owner_id=me);
 delete from library.events where actor=me or book in (select id from library.books where owner_id=me);
 delete from library.books where owner_id=me;
 delete from auth.users where id=me;
end $$;
revoke execute on function public.library_block,public.library_is_admin,public.library_delete_account from public,anon;
grant execute on function public.library_block,public.library_is_admin,public.library_delete_account to authenticated;
create or replace function public.library_catalog(q text default '', mode text default 'public', skip int default 0, filters jsonb default '{}')
returns table(id uuid, metadata jsonb, page_count int, quality numeric, authenticity numeric, votes bigint, state text, reason text, match_id uuid)
language sql stable security definer set search_path='',extensions as $$
 with ranked as (
 select b.*, r.*, library.norm(concat_ws(' ',metadata->>'title',metadata->>'author')) title,
 library.norm(concat_ws(' ',metadata->>'keywords',metadata->>'description')) details
 from library.books b cross join lateral (
 select round(avg(quality),2) quality,round(avg(authenticity),2) authenticity,count(*) votes
 from library.ratings where book=b.id) r
 where (case mode when 'public' then state='published' and not exists(select from library.blocks where reader=auth.uid() and publisher=b.owner_id) when 'blocked' then state='published' and exists(select from library.blocks where reader=auth.uid() and publisher=b.owner_id) when 'mine' then owner_id=auth.uid()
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
