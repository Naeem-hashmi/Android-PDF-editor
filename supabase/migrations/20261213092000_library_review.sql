-- Never expose a review reason to readers who blocked a publisher.
create or replace function library.admin() returns boolean language sql stable set search_path='' as $$
 select exists(select from auth.users where id=auth.uid() and raw_app_meta_data->>'library_admin'='true'
 and (banned_until is null or banned_until<now()) and auth.jwt()->'app_metadata'->>'provider'='google')
$$;

create function public.library_reports(book_id uuid)
returns table(kind text,reason text,reported_at timestamptz)
language sql stable security definer set search_path='' as $$
 select action,detail,created from library.events where library.admin() and book=book_id
 and action in ('copyright','report_book','report_user') order by created desc limit 100
$$;
revoke execute on function public.library_reports from public,anon;
grant execute on function public.library_reports to authenticated;

-- Books are immutable. An approved revision gets its own ID, so offline updates are opt-in.
create function public.library_revision(previous_id uuid)
returns uuid language sql stable security definer set search_path='' as $$
 select n.id from library.books o join library.books n on n.owner_id=o.owner_id
 where o.id=previous_id and o.state='published' and n.state='published' and n.created>o.created
 and library.norm(o.metadata->>'title')=library.norm(n.metadata->>'title')
 and library.norm(o.metadata->>'author')=library.norm(n.metadata->>'author')
 order by n.created desc limit 1
$$;
grant execute on function public.library_revision to anon,authenticated;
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
 and (not (filters ? 'id') or b.id::text=filters->>'id') and metadata @> (filters-'rating'-'id') and coalesce((r.quality+r.authenticity)/2,0)>=coalesce((filters->>'rating')::numeric,0)
 ), results as (select *,setweight(to_tsvector('simple',title),'A') || setweight(to_tsvector('simple',details),'B') doc,
 plainto_tsquery('simple',library.norm(q)) query from ranked)
 select id,metadata,jsonb_array_length(pages),quality,authenticity,votes,state,
 case when mode in ('mine','admin') then reason end,case when mode='admin' then match_id end
 from results where q='' or doc @@ query or title like '%'||library.norm(q)||'%' or word_similarity(library.norm(q),title)>0.5
 order by ts_rank(doc,query) desc, (coalesce((quality+authenticity)*votes/2,0)+15)/(votes+5) desc,created desc,id
 limit 30 offset greatest(0,skip)
$$;
