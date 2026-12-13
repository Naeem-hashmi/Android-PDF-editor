-- Keep exactly the original three-word hashes, including shorter books.
-- Stream the words once instead of repeatedly slicing a variable-length text array.
create or replace function library.shingles(body text) returns bigint[]
language sql immutable set search_path='' as $$
 with triples as (
   select i, word, lead(word) over w as second_word, lead(word,2) over w as third_word
   from unnest(string_to_array(body,' ')) with ordinality as tokens(word,i)
   window w as (order by i)
 )
 select array_agg(distinct hashtextextended(concat_ws(' ',word,second_word,third_word),0))
 from triples where i=1 or third_word is not null
$$;

-- Avoid quadratic array overlap on two long books. INTERSECT already tests
-- containment exactly and each stored sequence contains distinct hashes.
create or replace function public.publish_book(meta jsonb, content jsonb, blank_pages int[] default '{}', justification text default '')
returns text language plpgsql security definer set search_path='' set statement_timeout='30s' as $$
declare
 actor_id uuid := library.can_contribute();
 body text; fp bytea; seq bigint[]; sig bigint[]; matched uuid; new_id uuid; result text;
begin
 if jsonb_typeof(meta) is distinct from 'object' or length(meta::text)>12000
 or meta - array['title','author','publisher','year','edition','isbn','translator','language','category','description','keywords'] <> '{}'
 or nullif(library.norm(meta->>'title'),'') is null or nullif(library.norm(meta->>'author'),'') is null
 or exists(select from jsonb_each(meta) where jsonb_typeof(value)<>'string')
 or jsonb_typeof(content) is distinct from 'array' or jsonb_array_length(content) not between 1 and 5000
 then raise exception 'Invalid book'; end if;
 if octet_length(content::text)>8000000 then raise exception 'Book text exceeds 8 MB'; end if;
 if length(justification)>1000 then raise exception 'Reason exceeds 1000 characters'; end if;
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
 or fingerprint=fp or cardinality(b.sequences)>0 and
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
notify pgrst, 'reload schema';
