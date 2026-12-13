-- Run in the test project only. All fixtures roll back.
begin;
set local statement_timeout='30s';
do $$
declare
 u uuid:=gen_random_uuid(); sample text; w text[]; legacy bigint[];
 pages jsonb; started timestamptz; answer text;
begin
 foreach sample in array array['a','a b','a b c','ایک دو تین چار پانچ','x y z x y z'] loop
   w:=string_to_array(sample,' ');
   select array_agg(distinct hashtextextended(array_to_string(w[i:i+2],' '),0))
     into legacy from generate_series(1,greatest(1,cardinality(w)-2)) i;
   assert legacy=library.shingles(sample);
 end loop;
 insert into auth.users(id,email,email_confirmed_at,raw_app_meta_data)
 values (u,u::text||'@example.com',now(),'{}');
 perform set_config('request.jwt.claims',json_build_object('sub',u,'app_metadata',json_build_object('provider','google'))::text,true);
 select jsonb_agg(page order by n) into pages from (
   select n,string_agg('کتاب '||(n*200+i)::text,' ' order by i) page
   from generate_series(1,500)n cross join generate_series(1,200)i group by n
 ) p;
 started:=clock_timestamp();
 answer:=public.publish_book('{"title":"Large book","author":"QA"}',pages);
 assert answer='published';
 perform set_config('test.duration',extract(milliseconds from clock_timestamp()-started)::text,true);
 assert (select jsonb_array_length(hashes)=500 from library.books where owner_id=u);
 answer:=public.publish_book('{"title":"Second title","author":"Someone else"}',pages - 0);
 assert answer='reason_required';
end $$;
select current_setting('test.duration') as publish_ms;
rollback;
