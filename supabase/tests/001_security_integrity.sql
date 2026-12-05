-- Suite SQL independente, sem pgTAP. Executar APÓS a migração, como postgres,
-- somente em projeto de TESTE. Todos os efeitos são revertidos por ROLLBACK;
-- depois dele há apenas um SELECT de relatório, sem gravação.
-- Não foi executada nesta etapa. Fixtures de storage.objects NÃO são uploads
-- reais: testam RLS/integridade SQL, não o serviço HTTP nem o decoder externo.
-- SQL Editor: colar TODO o arquivo, como postgres, no projeto DESCARTÁVEL.
-- Não executar por trechos nem trocar ROLLBACK por COMMIT.
begin;
do $$ begin
 if current_user<>'postgres' then
  raise exception 'Executar a suíte no SQL Editor com o papel postgres';
 end if;
 if to_regclass('public.assessments') is null or to_regclass('public.point_transactions') is null
   or to_regprocedure('public.update_assessment(uuid,text[],text,integer)') is null then
  raise exception 'Migração ausente/incompleta: executar primeiro 202611070001_initial_schema.sql';
 end if;
 if to_regnamespace('acessa_test') is not null then
  raise exception 'Schema acessa_test já existe: interromper e verificar rollback; não apagar dados automaticamente';
 end if;
end $$;
-- Simular somente a sessão da API de Storage para exclusões de METADADOS de
-- fixtures. O trigger nativo continua instalado; flag e fixtures são revertidos.
-- Nunca levar esta flag/estes DELETEs para a migração ou operação de produção.
set local storage.allow_delete_query = 'true';
create schema acessa_test;
revoke all on schema acessa_test from public;
grant usage on schema acessa_test to anon,authenticated,service_role;
create table acessa_test.results(label text primary key);
grant insert,select on acessa_test.results to anon,authenticated,service_role;
create function acessa_test.ok(condition boolean,label text) returns void
language plpgsql set search_path='' as $$
begin
 if condition is distinct from true then raise exception 'FALHOU: %',label; end if;
 insert into acessa_test.results values(label);
 raise notice 'OK: %',label;
end $$;
create function acessa_test.fails(statement text,expected_state text,label text,fragment text default null) returns void
language plpgsql set search_path='' as $$
declare actual_state text; actual_message text;
begin
 begin
  execute statement;
 exception when others then
  get stacked diagnostics actual_state=returned_sqlstate,actual_message=message_text;
 end;
 if actual_state is distinct from expected_state or
   (fragment is not null and coalesce(position(fragment in actual_message),0)=0) then
  raise exception 'FALHOU: %. SQLSTATE esperado: %; obtido: %; mensagem original: %',
   label,expected_state,coalesce(actual_state,'nenhum erro'),coalesce(actual_message,'nenhuma');
 end if;
 perform acessa_test.ok(true,label || ' [SQLSTATE=' || actual_state || ']');
end $$;
create function acessa_test.place(n integer) returns uuid
language sql immutable set search_path='' as $$ select md5('acessa-test-place-' || n::text)::uuid $$;
create function acessa_test.login(uid text,role_name text) returns void
language plpgsql set search_path='' as $$
begin
 perform set_config('request.jwt.claim.sub',coalesce(uid,''),true);
 perform set_config('request.jwt.claim.role',role_name,true);
 perform set_config('request.jwt.claims',jsonb_build_object('sub',uid,'role',role_name)::text,true);
end $$;
revoke all on all functions in schema acessa_test from public;
grant execute on all functions in schema acessa_test to anon,authenticated,service_role;

-- UUIDs exclusivos: se já existirem, falhar sem sobrescrever conta real.
insert into auth.users(id,email,aud,role) values
 ('10000000-0000-4000-8000-000000000001','acessa-sql-a@example.invalid','authenticated','authenticated'),
 ('20000000-0000-4000-8000-000000000002','acessa-sql-b@example.invalid','authenticated','authenticated');
insert into public.establishments(id,name,category_id,category_label,address,neighborhood)
 select acessa_test.place(n),'Local SQL ' || n,'food','Alimentação','Endereço de teste','Teste'
 from generate_series(1,50) n;

-- Simular outra funcionalidade e políticas permissivas existentes. As guardas
-- do Acessa devem continuar protegendo seu bucket e não bloquear o bucket alheio.
insert into storage.buckets(id,name,public) values('acessa-test-unrelated','acessa-test-unrelated',false);
create policy acessa_test_objects_permissive on storage.objects for all to authenticated using(true) with check(true);
create policy acessa_test_anon_select on storage.objects for select to anon using(true);
create policy acessa_test_anon_insert on storage.objects for insert to anon with check(true);
create policy acessa_test_buckets_permissive on storage.buckets for all to authenticated using(true) with check(true);

select acessa_test.ok((select count(*)=2 from public.profiles where id in
 ('10000000-0000-4000-8000-000000000001','20000000-0000-4000-8000-000000000002')),'Auth cria perfis');
select acessa_test.ok((select count(*)=12 from public.accessibility_criteria),'Catálogo tem 12 critérios');
select acessa_test.ok((select count(*)=21 and bool_and(relrowsecurity) from pg_class c join pg_namespace n on n.oid=c.relnamespace
 where n.nspname in ('public','acessa_private') and c.relkind='r'
 and c.relname in ('accessibility_needs','profiles','user_accessibility_needs','place_categories','establishments',
  'checklist_sections','accessibility_criteria','establishment_features','photo_categories','assessments','assessment_answers','community_reviews',
  'establishment_photos','photo_batches','contributions','point_transactions','levels','achievements','user_achievements',
  'photo_verifications','rewarded_photo_content')),'RLS em dados pessoais e domínio');
select acessa_test.ok(not exists(select 1 from pg_proc p join pg_namespace n on n.oid=p.pronamespace
 where p.prosecdef and (n.nspname='acessa_private' or (n.nspname='public' and p.proname in
 ('submit_assessment','update_assessment','edit_assessment_note','prepare_photo_batch','finalize_photo_batch',
  'attest_photo_content','edit_photo','submit_community_review','list_public_assessments','list_public_reviews',
  'list_public_photos','establishment_assessment_statistics')))
 and not coalesce(p.proconfig @> array['search_path=""'],false)),'Todos os definers fixam search_path vazio');
select acessa_test.ok(not has_function_privilege('anon','public.submit_assessment(uuid,uuid,text[],text)','execute')
 and not has_function_privilege('authenticated','public.attest_photo_content(uuid,uuid,text,text,bigint,text)','execute')
 and not has_function_privilege('service_role','acessa_private.unlock_achievements(uuid)','execute'),
 'EXECUTE restrito para anon, cliente e helpers');

set local role anon;
select acessa_test.login(null,'anon');
select acessa_test.ok((select count(*)=7 from public.place_categories),'Anon lê catálogo');
select acessa_test.fails('select * from public.profiles','42501','Anon não lê perfis');
select acessa_test.fails('select * from public.assessments','42501','Anon não lê checklist bruto');
select acessa_test.fails('select * from public.community_reviews','42501','Anon não lê reviews brutos');
select acessa_test.fails($s$select public.submit_assessment(gen_random_uuid(),acessa_test.place(1),array['ramp'],'')$s$,
 '42501','Anon não envia checklist');
select acessa_test.fails($s$select public.list_public_assessments(acessa_test.place(1),null,0)$s$,
 'P0001','Limite nulo não libera leitura ilimitada');
reset role;

set local role authenticated;
select acessa_test.login(null,'authenticated');
select acessa_test.fails($s$select public.submit_assessment(gen_random_uuid(),acessa_test.place(1),array['ramp'],'')$s$,
 'P0001','Papel autenticado sem UID não concede pontos','Autenticação');
select acessa_test.login('30000000-0000-4000-8000-000000000003','authenticated');
select acessa_test.fails($s$select public.submit_assessment(gen_random_uuid(),acessa_test.place(1),array['ramp'],'')$s$,
 'P0001','UID sem perfil existente não concede pontos','Perfil inexistente');
select acessa_test.login('10000000-0000-4000-8000-000000000001','authenticated');
select acessa_test.ok((select count(*)=1 from public.profiles),'A vê apenas seu perfil');
update public.profiles set name='Nome privado A',initials='NA' where id=auth.uid();
insert into public.user_accessibility_needs values(auth.uid(),'motor');
select acessa_test.fails($s$insert into public.user_accessibility_needs values('20000000-0000-4000-8000-000000000002','visual')$s$,
 '42501','A não altera necessidades de B');
select acessa_test.fails($s$update public.profiles set id=gen_random_uuid() where id=auth.uid()$s$,
 '42501','Titular não altera UUID do perfil');
select acessa_test.fails($s$insert into public.user_achievements(user_id,achievement_id) values(auth.uid(),'b1')$s$,
 '42501','Cliente não concede conquista');
select acessa_test.fails($s$insert into public.point_transactions(user_id,establishment_id,contribution_id,amount)
 values(auth.uid(),acessa_test.place(1),gen_random_uuid(),999)$s$,'42501','Cliente não insere pontos');
select acessa_test.fails('update public.levels set minimum_points=0','42501','Cliente não altera níveis');
select acessa_test.fails('select acessa_private.unlock_achievements(auth.uid())','42501','Cliente não executa helper de conquistas');

select acessa_test.fails($s$select public.submit_assessment(gen_random_uuid(),acessa_test.place(1),null::text[],'')$s$,
 'P0001','Payload de critérios ausente continua inválido');
select acessa_test.fails($s$select public.submit_assessment(gen_random_uuid(),acessa_test.place(1),array['ramp','ramp'],'')$s$,
 'P0001','Critérios repetidos rejeitados');
select acessa_test.fails($s$select public.submit_assessment(gen_random_uuid(),acessa_test.place(1),array['inventado'],'')$s$,
 'P0001','Critério desconhecido rejeitado');
select acessa_test.fails($s$select public.submit_assessment(gen_random_uuid(),acessa_test.place(1),array['ramp',null],'')$s$,
 'P0001','Critério nulo rejeitado');
select public.submit_assessment('a1000000-0000-4000-8000-000000000001',acessa_test.place(1),array[]::text[],'Nota privada');
select public.submit_assessment('a1000000-0000-4000-8000-000000000001',acessa_test.place(1),array[]::text[],'Nota privada');
select acessa_test.ok((select score=0 from public.assessments where id='a1000000-0000-4000-8000-000000000001'),
 'Doze respostas negativas equivalem a zero');
select acessa_test.ok((select count(*)=12 from public.assessment_answers),'Todas as respostas são persistidas');
select acessa_test.ok((select count(*)=12 and not bool_or(present) from public.assessment_answers
 where assessment_id='a1000000-0000-4000-8000-000000000001'),'Zero exige doze respostas false persistidas');
select acessa_test.ok((select total_points=50 and total_assessments=1 and total_contributions=1 from public.my_statistics),
 'Retry de envio concede apenas 50 pontos e um evento');
select acessa_test.fails($s$select public.submit_assessment(gen_random_uuid(),acessa_test.place(1),array['ramp'],'')$s$,
 '23505','Outro UUID para mesmo usuário e local não remunera');
select acessa_test.fails($s$select public.submit_assessment('a1000000-0000-4000-8000-000000000001',
 acessa_test.place(2),array['ramp'],'Nota privada')$s$,'P0001','ID não troca de estabelecimento');
select acessa_test.ok(public.update_assessment('a1000000-0000-4000-8000-000000000001',array['ramp','braille'],'Revisado',1)=2,
 'Atualização incrementa revisão');
select acessa_test.ok((select score=17 and not verified from public.assessments where id='a1000000-0000-4000-8000-000000000001'),
 'Atualização recalcula nota');
select acessa_test.ok(public.update_assessment('a1000000-0000-4000-8000-000000000001',array['braille','ramp'],'Revisado',1)=2,
 'Retry da edição com versão antiga e mesmo conteúdo é idempotente');
select acessa_test.fails($s$select public.update_assessment('a1000000-0000-4000-8000-000000000001',array['ramp'],'Perdida',1)$s$,
 'P0001','Edição divergente com versão antiga falha','Conflito');
select acessa_test.fails($s$select public.update_assessment('a1000000-0000-4000-8000-000000000001',null::text[],'',2)$s$,
 'P0001','Edição sem payload rejeitada');
select acessa_test.fails('update public.assessment_answers set present=true','42501','Respostas não são editáveis por DML direto');
select acessa_test.ok((select total_points=50 and total_assessments=1 and total_contributions=1 from public.my_statistics),
 'Editar não cria pontos nem contribuição nem progresso');
select acessa_test.ok((select checklist_score=17 and points=50 from public.my_history where kind='checklist'),
 'Histórico reflete nota atual e recompensa única');

select public.submit_community_review('c1000000-0000-4000-8000-000000000001',acessa_test.place(1),
 'Comentário escolhido para publicação',90,'Pseudônimo A','PA',null);
select public.submit_community_review('c1000000-0000-4000-8000-000000000001',acessa_test.place(1),
 'Comentário escolhido para publicação',90,'Pseudônimo A','PA',null);
select acessa_test.ok((select total_points=50 and total_contributions=2 from public.my_statistics),
 'Review não inventa 20 pontos e retry não duplica histórico');
reset role;

-- Verificação preexistente deve cair quando o conteúdo muda.
update public.assessments set verified=true where id='a1000000-0000-4000-8000-000000000001';
set local role authenticated;
select acessa_test.login('10000000-0000-4000-8000-000000000001','authenticated');
select public.update_assessment('a1000000-0000-4000-8000-000000000001',array['ramp','braille'],'Nova observação',2);
select acessa_test.ok((select not verified and revision=3 from public.assessments where id='a1000000-0000-4000-8000-000000000001'),
 'Edição invalida verificação antiga');
-- Testar todas as notas sem criar novas contribuições.
do $$ declare k integer; ids text[]; rev integer:=3; expected integer[]:=array[0,8,17,25,33,42,50,58,67,75,83,92,100]; begin
 for k in 0..12 loop
  select coalesce(array_agg(id order by position),array[]::text[]) into ids from
    (select id,position from public.accessibility_criteria order by position limit k) s;
  rev:=public.update_assessment('a1000000-0000-4000-8000-000000000001',ids,'Nota ' || k,rev);
  perform acessa_test.ok((select score=expected[k+1] from public.assessments where id='a1000000-0000-4000-8000-000000000001'),
   'Arredondamento para ' || k || ' critérios');
  if k=0 then
   perform acessa_test.ok((select score=0 and not verified from public.assessments where id='a1000000-0000-4000-8000-000000000001'),
     'Edição para zero recalcula e preserva validade');
   perform acessa_test.ok((select total_points=50 and total_assessments=1 from public.my_statistics),
     'Edição para zero não paga novamente');
  end if;
 end loop;
end $$;
select acessa_test.ok((select count(*)=1 and sum(amount)=50 from public.point_transactions),'Treze edições mantêm uma recompensa');

select acessa_test.login('20000000-0000-4000-8000-000000000002','authenticated');
select acessa_test.ok((select count(*)=0 from public.user_accessibility_needs),'B não vê necessidades de A');
select acessa_test.ok((select count(*)=0 from public.assessments),'B não lê linha privada de A');
select acessa_test.ok((select count(*)=0 from public.point_transactions),'B não vê pontos de A');
select acessa_test.fails($s$select public.update_assessment('a1000000-0000-4000-8000-000000000001',array['ramp'],'Ataque',15)$s$,
 'P0001','B não edita avaliação de A');
select acessa_test.ok((select count(*)=1 from public.list_public_assessments(acessa_test.place(1))),'B consulta checklist público');
select acessa_test.ok((select not (to_jsonb(a) ?| array['user_id','note','name','email','username','need_id'])
 from public.list_public_assessments(acessa_test.place(1)) a),'Checklist público não contém identidade ou nota privada');
select acessa_test.ok((select public_name='Pseudônimo A' and shared_need_id is null and not(to_jsonb(r) ? 'user_id')
 from public.list_public_reviews(acessa_test.place(1)) r),'Review público usa pseudônimo e não publica necessidade privada');
select public.submit_assessment('a2000000-0000-4000-8000-000000000002',acessa_test.place(2),array['ramp'],'B');
reset role;

-- FKs compostas: nem um escritor privilegiado consegue cruzar autor/local/fonte.
select acessa_test.fails($s$insert into public.contributions(user_id,establishment_id,kind,assessment_id)
 values('20000000-0000-4000-8000-000000000002',acessa_test.place(1),'checklist','a1000000-0000-4000-8000-000000000001')$s$,
 '23505','Fonte já usada não gera outra contribuição');
select acessa_test.fails($s$update public.contributions set user_id='20000000-0000-4000-8000-000000000002'
 where assessment_id='a1000000-0000-4000-8000-000000000001'$s$,'23503','FK impede contribuição de outro autor');
select acessa_test.fails($s$update public.contributions set establishment_id=acessa_test.place(2)
 where assessment_id='a1000000-0000-4000-8000-000000000001'$s$,'23503','FK impede contribuição de outro local');
select acessa_test.fails($s$insert into public.point_transactions(user_id,establishment_id,contribution_id,assessment_id,amount)
 select user_id,establishment_id,id,'a1000000-0000-4000-8000-000000000001',50 from public.contributions
 where assessment_id='a1000000-0000-4000-8000-000000000001'$s$,'23505','Ledger não duplica checklist');
select acessa_test.fails($s$update public.point_transactions set amount=50 where assessment_id='a1000000-0000-4000-8000-000000000001'$s$,
 'P0001','Ledger não admite UPDATE mesmo privilegiado');
select acessa_test.fails($s$delete from public.point_transactions where assessment_id='a1000000-0000-4000-8000-000000000001';
 insert into public.point_transactions(user_id,establishment_id,contribution_id,assessment_id,amount)
 select '20000000-0000-4000-8000-000000000002',establishment_id,id,assessment_id,50 from public.contributions
 where assessment_id='a1000000-0000-4000-8000-000000000001'$s$,'23503','FK impede pagar fonte de outro autor');
select acessa_test.fails($s$delete from public.point_transactions where assessment_id='a1000000-0000-4000-8000-000000000001';
 insert into public.point_transactions(user_id,establishment_id,contribution_id,assessment_id,amount)
 select user_id,acessa_test.place(2),id,assessment_id,50 from public.contributions
 where assessment_id='a1000000-0000-4000-8000-000000000001'$s$,'23503','FK impede pagar fonte de outro estabelecimento');
select acessa_test.fails($s$delete from public.point_transactions where assessment_id='a1000000-0000-4000-8000-000000000001';
 insert into public.point_transactions(user_id,establishment_id,contribution_id,assessment_id,amount)
 select user_id,establishment_id,id,assessment_id,500 from public.contributions
 where assessment_id='a1000000-0000-4000-8000-000000000001'$s$,'23514','CHECK impede valor de recompensa adulterado');
select acessa_test.fails($s$delete from public.assessment_answers where assessment_id='a1000000-0000-4000-8000-000000000001'
 and criterion_id='ramp'; set constraints all immediate$s$,'P0001','Constraint diferido impede checklist incompleto');
select acessa_test.fails($s$update public.assessments set score=1 where id='a1000000-0000-4000-8000-000000000001';
 set constraints all immediate$s$,'P0001','Constraint diferido impede nota manipulada');
set constraints all immediate;
set constraints all deferred;

-- Preparação de lote e acesso ao Storage.
set local role authenticated;
select acessa_test.login('10000000-0000-4000-8000-000000000001','authenticated');
select public.prepare_photo_batch('b1000000-0000-4000-8000-000000000001',acessa_test.place(1),
 '[{"id":"f1000000-0000-4000-8000-000000000001","category":"Elevador","caption":"Painel"},
   {"id":"f1000000-0000-4000-8000-000000000002","category":"Banheiro","caption":""},
   {"id":"f1000000-0000-4000-8000-000000000003","category":"Outro"}]');
select public.prepare_photo_batch('b1000000-0000-4000-8000-000000000001',acessa_test.place(1),
 '[{"id":"f1000000-0000-4000-8000-000000000001","category":"Elevador","caption":"Painel"},
   {"id":"f1000000-0000-4000-8000-000000000002","category":"Banheiro","caption":""},
   {"id":"f1000000-0000-4000-8000-000000000003","category":"Outro"}]');
select acessa_test.ok((select count(*)=3 from public.establishment_photos),'Retry de preparo não duplica fotos');
select acessa_test.fails($s$select public.prepare_photo_batch('b1000000-0000-4000-8000-000000000099',acessa_test.place(2),
 '[{"id":"f1000000-0000-4000-8000-000000000001","category":"Outro"}]')$s$,
 '23505','Mesmo photo_id não entra em outro lote');
select acessa_test.fails($s$select public.prepare_photo_batch('b1000000-0000-4000-8000-000000000099',acessa_test.place(2),
 '[{"id":"f1000000-0000-4000-8000-000000000099","category":"Inventada"}]')$s$,
 '23503','Categoria de foto inválida rejeitada');
select acessa_test.ok((select count(*)=1 from public.photo_batches),'Falha no preparo reverte lote incompleto');
select acessa_test.ok((select caption='Banheiro' and object_path=id::text from public.establishment_photos
 where id='f1000000-0000-4000-8000-000000000002'),'Legenda padrão e caminho sem UID pessoal');
select acessa_test.ok((select count(*)=0 from public.list_public_photos(acessa_test.place(1))),'Rascunho não é público');
select acessa_test.fails($s$select public.finalize_photo_batch('b1000000-0000-4000-8000-000000000001')$s$,
 'P0001','Lote sem upload não concede pontos','Upload');
select acessa_test.fails($s$insert into storage.objects(id,bucket_id,name,owner_id,version,metadata)
 values(gen_random_uuid(),'establishment-photos','arbitrario',auth.uid()::text,'v1','{"size":100,"mimetype":"image/jpeg"}')$s$,
 '42501','Upload sem reserva bloqueado');
-- Somente metadados de fixture; produção usa sempre API de Storage.
insert into storage.objects(id,bucket_id,name,owner_id,version,metadata)
 select id,'establishment-photos',object_path,user_id::text,'00000000-0000-4000-8000-000000000001',
  '{"size":100,"mimetype":"image/jpeg"}'::jsonb from public.establishment_photos
 where id='f1000000-0000-4000-8000-000000000001';
select acessa_test.fails($s$select public.finalize_photo_batch('b1000000-0000-4000-8000-000000000001')$s$,
 'P0001','Upload sozinho não é prova de conteúdo','verificação');
select acessa_test.fails($s$select public.attest_photo_content('f1000000-0000-4000-8000-000000000001',
 'f1000000-0000-4000-8000-000000000001','v1',repeat('a',64),100,'image/jpeg')$s$,
 '42501','Aplicativo não pode atestar seu próprio hash');
select acessa_test.fails('select * from acessa_private.photo_verifications','42501','Atestados não são públicos');
with changed as (delete from storage.objects where bucket_id='establishment-photos' returning id)
 select acessa_test.ok((select count(*)=0 from changed),'RLS impede apagar objeto mesmo com política permissiva');
with changed as (update storage.objects set name='novo' where bucket_id='establishment-photos' returning id)
 select acessa_test.ok((select count(*)=0 from changed),'RLS impede overwrite/move sem revogar grant global');
with changed as (update storage.buckets set public=true where id='establishment-photos' returning id)
 select acessa_test.ok((select count(*)=0 from changed),'RLS impede tornar bucket da aplicação público');
-- Mesmo papel conserva as operações da funcionalidade alheia.
insert into storage.objects(id,bucket_id,name,owner_id,version,metadata) values
 ('eeeeeeee-0000-4000-8000-000000000001','acessa-test-unrelated','original.jpg',auth.uid()::text,
 '00000000-0000-4000-8000-000000000001','{"size":100,"mimetype":"image/jpeg"}');
with changed as (update storage.objects set name='renomeado.jpg' where bucket_id='acessa-test-unrelated' returning id)
 select acessa_test.ok((select count(*)=1 from changed),'Atualização em outro bucket preservada');
with changed as (delete from storage.objects where bucket_id='acessa-test-unrelated' returning id)
 select acessa_test.ok((select count(*)=1 from changed),'Exclusão em outro bucket preservada');
with changed as (update storage.buckets set public=false where id='acessa-test-unrelated' returning id)
 select acessa_test.ok((select count(*)=1 from changed),'Gestão de outro bucket preservada');
select acessa_test.login('20000000-0000-4000-8000-000000000002','authenticated');
select acessa_test.ok((select count(*)=0 from storage.objects where bucket_id='establishment-photos'),'B não lê rascunho de A');
select acessa_test.fails($s$insert into storage.objects(id,bucket_id,name,owner_id,version,metadata)
 values(gen_random_uuid(),'establishment-photos','f1000000-0000-4000-8000-000000000002',auth.uid()::text,'v1',
 '{"size":100,"mimetype":"image/jpeg"}')$s$,'42501','B não ocupa caminho reservado de A');
select acessa_test.fails($s$select public.finalize_photo_batch('b1000000-0000-4000-8000-000000000001')$s$,
 'P0001','B não finaliza lote de A');
reset role;

-- Completar fixtures de upload como administrador de teste.
insert into storage.objects(id,bucket_id,name,owner_id,version,metadata)
 select id,'establishment-photos',object_path,user_id::text,'00000000-0000-4000-8000-000000000001',
 '{"size":100,"mimetype":"image/jpeg"}'::jsonb from public.establishment_photos
 where id in ('f1000000-0000-4000-8000-000000000002','f1000000-0000-4000-8000-000000000003');
set local role service_role;
select acessa_test.login(null,'service_role');
select acessa_test.ok((select rolbypassrls from pg_roles where rolname='service_role'),'Service role mantém BYPASSRLS padrão');
insert into public.establishments(id,name,category_id,category_label,address,neighborhood)
 values(acessa_test.place(51),'Importação administrativa','food','Alimentação','Endereço teste','Teste');
update public.establishments set description='Importado por backend seguro' where id=acessa_test.place(51);
insert into public.establishment_features(establishment_id,criterion_id,present)
 values(acessa_test.place(51),'ramp',false);
select acessa_test.ok((select description='Importado por backend seguro' from public.establishments where id=acessa_test.place(51)),
 'Backend importa e atualiza estabelecimento');
select acessa_test.fails($s$insert into public.establishment_features(establishment_id,criterion_id,present)
 values(acessa_test.place(51),'inventado',true)$s$,'23503','Importação administrativa mantém integridade de recursos');
select acessa_test.ok(not has_table_privilege('service_role','public.point_transactions','INSERT')
 and not has_table_privilege('service_role','public.user_achievements','INSERT'),
 'Importador não ganha DML de pontos ou conquistas');
select acessa_test.fails($s$select public.attest_photo_content('f1000000-0000-4000-8000-000000000001',
 'f1000000-0000-4000-8000-000000000001','versao-errada',repeat('a',64),100,'image/jpeg')$s$,
 'P0001','Atestado deve corresponder à versão real');
select acessa_test.fails($s$select public.attest_photo_content('f1000000-0000-4000-8000-000000000001',
 'f1000000-0000-4000-8000-000000000001','00000000-0000-4000-8000-000000000001',repeat('a',64),101,'image/jpeg')$s$,
 'P0001','Atestado rejeita tamanho divergente');
select acessa_test.fails($s$select public.attest_photo_content('f1000000-0000-4000-8000-000000000001',
 'f1000000-0000-4000-8000-000000000001','00000000-0000-4000-8000-000000000001',null,100,'image/jpeg')$s$,
 'P0001','Atestado rejeita hash nulo');
select public.attest_photo_content(id,id,'00000000-0000-4000-8000-000000000001',
 repeat(case right(id::text,1) when '1' then 'a' when '2' then 'b' else 'c' end,64),100,'image/jpeg')
 from public.establishment_photos where batch_id='b1000000-0000-4000-8000-000000000001';
select acessa_test.fails($s$select public.attest_photo_content('f1000000-0000-4000-8000-000000000001',
 'f1000000-0000-4000-8000-000000000001','00000000-0000-4000-8000-000000000001',repeat('d',64),100,'image/jpeg')$s$,
 'P0001','Prova existente não pode ser reescrita');
reset role;
-- Simular alteração privilegiada do objeto após o atestado.
update storage.objects set version='00000000-0000-4000-8000-000000000002'
 where id='f1000000-0000-4000-8000-000000000001';
set local role authenticated;
select acessa_test.login('10000000-0000-4000-8000-000000000001','authenticated');
select acessa_test.fails($s$select public.finalize_photo_batch('b1000000-0000-4000-8000-000000000001')$s$,
 'P0001','Troca após atestado impede recompensa','alterado');
select acessa_test.ok((select total_points=50 from public.my_statistics),'Falha não paga foto parcialmente');
reset role;
update storage.objects set version='00000000-0000-4000-8000-000000000001'
 where id='f1000000-0000-4000-8000-000000000001';
set local role authenticated;
select acessa_test.login('10000000-0000-4000-8000-000000000001','authenticated');
select public.finalize_photo_batch('b1000000-0000-4000-8000-000000000001');
select public.finalize_photo_batch('b1000000-0000-4000-8000-000000000001');
select acessa_test.ok((select total_points=80 and total_photos=3 from public.my_statistics),'Três fotos valem 30 uma única vez');
select acessa_test.ok((select photos_count=3 and points=30 from public.my_history where kind='photo'),'Histórico agrupa lote');
select public.edit_photo('f1000000-0000-4000-8000-000000000001','Outro','Editada',true);
select acessa_test.ok((select count(*)=2 from public.list_public_photos(acessa_test.place(1))),'Ocultação retira foto pública');
select acessa_test.ok((select total_points=80 from public.my_statistics),'Editar ou ocultar não concede pontos');
select acessa_test.login('20000000-0000-4000-8000-000000000002','authenticated');
select acessa_test.ok((select count(*)=2 from public.list_public_photos(acessa_test.place(1))),'B vê só fotos publicadas não ocultas');
select acessa_test.ok((select count(*)=2 from storage.objects where bucket_id='establishment-photos'),'Storage respeita ocultação');
select acessa_test.fails($s$select public.edit_photo('f1000000-0000-4000-8000-000000000002','Outro','Ataque',true)$s$,
 'P0001','B não edita foto de A');
reset role;

-- Mesmo conteúdo, outros UUIDs/lotes/usuários: não pode receber novamente.
set local role authenticated;
select acessa_test.login('10000000-0000-4000-8000-000000000001','authenticated');
select public.prepare_photo_batch('b1000000-0000-4000-8000-000000000002',acessa_test.place(2),
 '[{"id":"f1000000-0000-4000-8000-000000000004","category":"Outro"}]');
select acessa_test.login('20000000-0000-4000-8000-000000000002','authenticated');
select public.prepare_photo_batch('b2000000-0000-4000-8000-000000000001',acessa_test.place(2),
 '[{"id":"f2000000-0000-4000-8000-000000000001","category":"Outro"}]');
select public.prepare_photo_batch('b2000000-0000-4000-8000-000000000002',acessa_test.place(2),
 '[{"id":"f2000000-0000-4000-8000-000000000002","category":"Outro"}]');
reset role;
insert into storage.objects(id,bucket_id,name,owner_id,version,metadata)
 select p.id,'establishment-photos',p.object_path,p.user_id::text,'00000000-0000-4000-8000-000000000001',
 '{"size":100,"mimetype":"image/jpeg"}'::jsonb from public.establishment_photos p
 where p.published_at is null;
set local role service_role;
select acessa_test.login(null,'service_role');
select public.attest_photo_content(id,id,'00000000-0000-4000-8000-000000000001',
 repeat(case when id='f2000000-0000-4000-8000-000000000002' then 'd' else 'a' end,64),100,'image/jpeg')
 from public.establishment_photos where published_at is null;
reset role;
set local role authenticated;
select acessa_test.login('10000000-0000-4000-8000-000000000001','authenticated');
select acessa_test.fails($s$select public.finalize_photo_batch('b1000000-0000-4000-8000-000000000002')$s$,
 'P0001','Mesmo conteúdo em outro local não remunera','já remunerado');
select acessa_test.login('20000000-0000-4000-8000-000000000002','authenticated');
select acessa_test.fails($s$select public.finalize_photo_batch('b2000000-0000-4000-8000-000000000001')$s$,
 'P0001','Mesmo conteúdo em outra conta não remunera','já remunerado');
select public.finalize_photo_batch('b2000000-0000-4000-8000-000000000002');
reset role;
select acessa_test.ok((select count(*)=4 from acessa_private.rewarded_photo_content),'Só quatro conteúdos exclusivos foram remunerados');
select acessa_test.ok((select sum(amount)=140 from public.point_transactions),'Saldo global confere: dois checklists e quatro fotos');
select acessa_test.fails($s$insert into public.point_transactions(user_id,establishment_id,contribution_id,photo_id,photo_batch_id,amount)
 select user_id,establishment_id,id,'f1000000-0000-4000-8000-000000000002',photo_batch_id,10 from public.contributions
 where photo_batch_id='b1000000-0000-4000-8000-000000000001'$s$,'23505','Ledger não remunera o mesmo objeto duas vezes');
select acessa_test.fails($s$update public.establishment_photos set user_id='20000000-0000-4000-8000-000000000002'
 where id='f1000000-0000-4000-8000-000000000002'$s$,'23503','FK impede foto de outro autor no lote');
select acessa_test.fails($s$insert into public.point_transactions(user_id,establishment_id,contribution_id,photo_id,photo_batch_id,amount)
 select user_id,establishment_id,id,'f1000000-0000-4000-8000-000000000004',photo_batch_id,10 from public.contributions
 where photo_batch_id='b1000000-0000-4000-8000-000000000001'$s$,
 'P0001','Foto não publicada não pode ser recompensada por ledger privilegiado');

-- Tombstone após exclusão de conta: somente metadados de TESTE são apagados.
delete from storage.objects where owner_id='20000000-0000-4000-8000-000000000002';
delete from auth.users where id='20000000-0000-4000-8000-000000000002';
select acessa_test.ok(exists(select 1 from acessa_private.rewarded_photo_content
 where content_sha256=repeat('d',64) and photo_id is null),'Digest persiste após exclusão da conta');
select acessa_test.ok(not exists(select 1 from public.point_transactions
 where user_id='20000000-0000-4000-8000-000000000002'),'Cascata elimina ledger da conta removida');

-- Duplicação dentro do mesmo lote deve reverter também as reservas de digest.
set local role authenticated;
select acessa_test.login('10000000-0000-4000-8000-000000000001','authenticated');
select public.prepare_photo_batch('b1000000-0000-4000-8000-000000000003',acessa_test.place(3),
 '[{"id":"f1000000-0000-4000-8000-000000000005","category":"Outro"},
   {"id":"f1000000-0000-4000-8000-000000000006","category":"Outro"}]');
reset role;
insert into storage.objects(id,bucket_id,name,owner_id,version,metadata)
 select p.id,'establishment-photos',p.object_path,p.user_id::text,'00000000-0000-4000-8000-000000000001',
 '{"size":100,"mimetype":"image/jpeg"}'::jsonb from public.establishment_photos p
 where p.batch_id='b1000000-0000-4000-8000-000000000003';
set local role service_role;
select acessa_test.login(null,'service_role');
select public.attest_photo_content(id,id,'00000000-0000-4000-8000-000000000001',repeat('e',64),100,'image/jpeg')
 from public.establishment_photos where batch_id='b1000000-0000-4000-8000-000000000003';
reset role;
set local role authenticated;
select acessa_test.login('10000000-0000-4000-8000-000000000001','authenticated');
select acessa_test.fails($s$select public.finalize_photo_batch('b1000000-0000-4000-8000-000000000003')$s$,
 'P0001','Duas fotos iguais no mesmo lote não remuneram','já remunerado');
select acessa_test.ok((select count(*)=0 from public.establishment_photos
 where batch_id='b1000000-0000-4000-8000-000000000003' and published_at is not null),'Falha reverte publicação parcial');
reset role;
select acessa_test.ok(not exists(select 1 from acessa_private.rewarded_photo_content where content_sha256=repeat('e',64)),
 'Falha reverte reserva parcial de digest');

-- Gamificação real: Ouro só na 50ª avaliação distinta, nenhuma regra inventada.
set local role authenticated;
select acessa_test.login('10000000-0000-4000-8000-000000000001','authenticated');
do $$ declare k integer; begin
 for k in 2..49 loop
  perform public.submit_assessment(md5('acessa-test-assessment-' || k::text)::uuid,
   acessa_test.place(k),array['ramp'],'');
 end loop;
end $$;
select acessa_test.ok((select current_assessments=49 and unlocked_at is null
 from public.my_achievement_progress where id='gold'),'Ouro não desbloqueia na 49ª');
select public.submit_assessment(md5('acessa-test-assessment-50')::uuid,acessa_test.place(50),array['ramp'],'');
select public.submit_assessment(md5('acessa-test-assessment-50')::uuid,acessa_test.place(50),array['ramp'],'');
select acessa_test.ok((select count(*)=1 from public.user_achievements where achievement_id='gold'),'Ouro desbloqueia uma vez na 50ª');
select acessa_test.ok((select count(*)=0 from public.user_achievements where achievement_id in ('b1','b2','b3')),
 'Badges sem regra não são inventados');
select acessa_test.ok((select level_id is null and total_points=2530 and total_assessments=50 from public.my_statistics),
 'Nível indefinido e saldo exato após 50 checklists mais três fotos');
reset role;
set constraints all immediate;

set local role anon;
select acessa_test.login(null,'anon');
select acessa_test.ok((select count(*)=0 from storage.objects where bucket_id='establishment-photos'),
 'Anon não lê objetos do app mesmo com SELECT permissivo');
select acessa_test.fails($s$insert into storage.objects(id,bucket_id,name,owner_id,version,metadata)
 values(gen_random_uuid(),'establishment-photos','arbitrario',null,'v1','{"size":100,"mimetype":"image/jpeg"}')$s$,
 '42501','Anon não faz upload mesmo com INSERT permissivo');
select acessa_test.ok((select count(*)=1 from public.list_public_assessments(acessa_test.place(1))),'Anon consulta checklist pela projeção');
select acessa_test.ok((select count(*)=1 from public.list_public_reviews(acessa_test.place(1))),'Anon consulta review pela projeção');
select acessa_test.fails('select * from public.establishment_photos','42501','Anon não lê registro bruto de foto');
reset role;
-- Contrato do relatório: 116 assertions diretas + 13 do loop 0..12 + 2 de
-- regressão no caso zero. Se a suíte mudar, atualizar esta contagem e a saída
-- após ROLLBACK juntas. O valor só é aprovado quando conferido NO BANCO.
do $$ declare actual_count integer; begin
 select count(*) into actual_count from acessa_test.results;
 if actual_count<>131 then
  raise exception 'FALHOU: contagem da suíte. Esperadas 131 assertions, observadas %',actual_count;
 end if;
end $$;
select count(*) as assertions_passed from acessa_test.results;
select 'ACESSA_TESTS_PASSED=' || count(*)::text as machine_readable_result from acessa_test.results;
select 'SUCESSO: todas as assertions passaram; fixtures e helpers serão revertidos.' as result;
rollback;

-- Último resultado do lote, visível mesmo quando o editor só mostra o SELECT
-- final. 131 NÃO é contagem presumida: o DO acima exige esse valor observado
-- antes do ROLLBACK. Só vale ao executar o arquivo INTEIRO sem nenhum erro.
-- A consulta adicional 002_verify_rollback.sql confere todas as fixtures.
select
 case when to_regnamespace('acessa_test') is null
   and not exists(select 1 from auth.users where id in
    ('10000000-0000-4000-8000-000000000001','20000000-0000-4000-8000-000000000002'))
   and not exists(select 1 from storage.buckets where id='acessa-test-unrelated')
  then 'SUITE_CONCLUIDA_COM_ROLLBACK' else 'FALHA_NA_LIMPEZA' end as status,
 131 as assertions_conferidas_antes_do_rollback,
 to_regnamespace('acessa_test') is null as schema_de_teste_removido,
 current_setting('server_version') as postgres_version,
 'Resultado válido somente para execução integral deste arquivo sem erro; confirmar 002_verify_rollback.sql' as observacao;
