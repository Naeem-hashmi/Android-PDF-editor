begin;
do $$
declare
 a uuid:=gen_random_uuid(); u uuid:=gen_random_uuid(); b uuid; report_id uuid; review_id uuid;
 addr text:=a::text||'@example.com';
begin
 insert into auth.users(id,email,email_confirmed_at,raw_app_meta_data) values
 (a,addr,now(),'{}'),(u,u::text||'@example.com',now(),'{}');
 insert into library.admin_accounts values(addr);
 perform set_config('request.jwt.claims',json_build_object('sub',a,'app_metadata',json_build_object('provider','google'),'amr',json_build_array(json_build_object('method','oauth')))::text,true);
 assert not public.library_is_admin();
 insert into auth.identities(user_id,provider_id,provider,identity_data) values(a,a::text,'google',jsonb_build_object('sub',a,'email',addr,'email_verified',true));
 assert public.library_is_admin();
 assert public.publish_book('{"title":"Dashboard sample","author":"QA"}','["Moderation workflow sample library"]')='published';
 select id into strict b from library.books where owner_id=a;
 perform set_config('request.jwt.claims',json_build_object('sub',u,'app_metadata',json_build_object('provider','google'))::text,true);
 begin perform public.dashboard_rows('Users'); raise exception 'dashboard exposed'; exception when insufficient_privilege then null; end;
 begin perform public.dashboard_action(a,'suspend_user','attack'); raise exception 'write allowed'; exception when insufficient_privilege then null; end;
 perform public.library_action(b,'rate','accurate text',4,5);
 perform public.library_action(b,'copyright','rights issue');
 perform set_config('request.jwt.claims',json_build_object('sub',a,'app_metadata',json_build_object('provider','google'),'amr',json_build_array(json_build_object('method','oauth')))::text,true);
 assert jsonb_array_length(public.dashboard_rows('Users',u::text))=1;
 report_id:=(public.dashboard_rows('Reports','rights issue')->0->>'id')::uuid;
 review_id:=(public.dashboard_rows('Reviews','accurate text')->0->>'id')::uuid;
 perform public.dashboard_action(report_id,'resolve','investigated');
 assert public.dashboard_rows('Reports','rights issue')->0->>'resolution'='investigated';
 perform public.dashboard_action(report_id,'reopen','appeal');
 perform public.dashboard_action(review_id,'hide_review','spam');
 assert (select votes=0 from public.library_catalog() where id=b);
 perform public.dashboard_action(review_id,'restore_review','rechecked');
 assert (select votes=1 from public.library_catalog() where id=b);
 perform public.library_action(b,'suspend');
 assert not exists(select from public.library_catalog() where id=b);
 perform public.library_action(b,'restore');
 perform public.dashboard_action(u,'suspend_user','spam');
 perform set_config('request.jwt.claims',json_build_object('sub',u,'app_metadata',json_build_object('provider','google'))::text,true);
 begin perform public.library_action(b,'rate','again',1,1); raise exception 'restriction bypassed';
 exception when raise_exception then assert sqlerrm like 'Your library contributions%'; end;
 perform set_config('request.jwt.claims',json_build_object('sub',a,'app_metadata',json_build_object('provider','google'),'amr',json_build_array(json_build_object('method','oauth')))::text,true);
 perform public.dashboard_action(u,'restore_user','appeal');
 assert not has_function_privilege('anon','public.dashboard_rows(text,text,integer)','execute');
end $$;
rollback;
