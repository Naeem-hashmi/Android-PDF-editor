begin;
do $$
declare
 u uuid:=gen_random_uuid(); r uuid:=gen_random_uuid(); b uuid; p uuid;
 m jsonb:='{"title":"كتاب","author":"Test Writer"}';
begin
 insert into auth.users(id,email_confirmed_at,raw_app_meta_data) values (u,now(),'{}'),(r,now(),'{}');
 perform set_config('request.jwt.claims',json_build_object('sub',u,'app_metadata',json_build_object('provider','google'))::text,true);
 assert public.publish_book(m,'["one two three four five six seven"]')='published';
 select id into strict b from public.library_catalog('کتاب') where metadata=m;
 assert public.library_page(b,0)->>'text'='one two three four five six seven';
 assert public.publish_book(m,'["different text"]')='reason_required';
 assert public.publish_book('{"title":"Partial","author":"Other"}','["two three four five"]')='reason_required';
 assert public.publish_book(m,'["one two three four five six seven"]','{}','edition')='pending';
 select id into strict p from public.library_catalog('','mine') where state='pending';
 assert public.publish_book('{"title":"Translation","author":"Test Writer"}','["یہ ایک کتاب ہے"]')='published';
 begin
 perform public.publish_book(m,'["fourth"]'); raise exception 'limit bypass';
 exception when raise_exception then assert sqlerrm='Daily limit reached'; end;
 perform set_config('request.jwt.claims',json_build_object('sub',r,'app_metadata',json_build_object('provider','google'))::text,true);
 assert public.library_page(p,0) is null;
 perform public.library_action(b,'report_book','missing pages');
 assert not exists(select from public.library_reports(b));
 perform public.library_action(b,'rate','',4,5);
 perform public.library_action(b,'rate','',5,4);
 assert (select votes=1 and quality=5 from public.library_catalog() where id=b);
 begin
 perform public.library_action(p,'approve'); raise exception 'approval bypass';
 exception when raise_exception then assert sqlerrm='Not permitted'; end;
 update auth.users set raw_app_meta_data='{"library_admin":true}' where id=r;
 perform public.library_action(p,'approve');
 assert public.library_page(p,0) is not null;
 assert public.library_is_admin();
 assert exists(select from public.library_reports(b));
 update library.books set created=now()-interval '1 hour' where id=b;
 assert public.library_revision(b)=p;
 assert (select id=p from public.library_catalog('','public',0,jsonb_build_object('id',p)));
 perform public.library_block(b,true);
 assert not exists(select from public.library_catalog() where id=b);
 assert exists(select from public.library_catalog('','blocked') where id=b);
 perform public.library_block(b,false);
 perform public.library_delete_account();
 assert not exists(select from auth.users where id=r);
 assert not has_function_privilege('anon','public.publish_book(jsonb,jsonb,integer[],text)','EXECUTE');
end $$;
rollback;
