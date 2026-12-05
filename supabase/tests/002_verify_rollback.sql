-- Somente leitura. Executar INTEGRALMENTE, como postgres, em outra consulta
-- depois da suíte. Confere limpeza, NÃO substitui nem aprova os testes.
-- Se a execução anterior falhou: executar ROLLBACK; isoladamente antes disto.
with fixture_places as (
 select md5('acessa-test-place-' || n::text)::uuid as id from generate_series(1,51) n
), remaining as (
 select
  to_regnamespace('acessa_test') is not null as schema_de_teste_presente,
  (select count(*) from auth.users where id in
   ('10000000-0000-4000-8000-000000000001','20000000-0000-4000-8000-000000000002')) as usuarios_ficticios,
  (select count(*) from public.profiles where id in
   ('10000000-0000-4000-8000-000000000001','20000000-0000-4000-8000-000000000002')) as perfis_ficticios,
  (select count(*) from public.establishments where id in(select id from fixture_places)) as locais_ficticios,
  (select count(*) from public.assessments where establishment_id in(select id from fixture_places)) as checklists_ficticios,
  (select count(*) from public.community_reviews where establishment_id in(select id from fixture_places)) as reviews_ficticios,
  (select count(*) from public.establishment_features where establishment_id in(select id from fixture_places)) as recursos_ficticios,
  (select count(*) from public.photo_batches where establishment_id in(select id from fixture_places)) as lotes_ficticios,
  (select count(*) from public.establishment_photos where establishment_id in(select id from fixture_places)) as fotos_ficticias,
  (select count(*) from public.contributions where establishment_id in(select id from fixture_places)) as contribuicoes_ficticias,
  (select count(*) from public.point_transactions where establishment_id in(select id from fixture_places)) as pontos_ficticios,
  (select count(*) from public.user_achievements where user_id in
   ('10000000-0000-4000-8000-000000000001','20000000-0000-4000-8000-000000000002')) as conquistas_ficticias,
  (select count(*) from storage.buckets where id='acessa-test-unrelated') as buckets_ficticios,
  (select count(*) from storage.objects where bucket_id='acessa-test-unrelated' or owner_id in
   ('10000000-0000-4000-8000-000000000001','20000000-0000-4000-8000-000000000002')
    or id='eeeeeeee-0000-4000-8000-000000000001') as objetos_ficticios,
  (select count(*) from pg_policies where schemaname='storage' and policyname in
   ('acessa_test_objects_permissive','acessa_test_anon_select','acessa_test_anon_insert','acessa_test_buckets_permissive')) as politicas_auxiliares,
  (select count(*) from acessa_private.rewarded_photo_content where content_sha256 in
    (repeat('a',64),repeat('b',64),repeat('c',64),repeat('d',64),repeat('e',64))) as digests_ficticios,
  (select count(*) from acessa_private.photo_verifications where photo_id::text like 'f1000000-%'
    or photo_id::text like 'f2000000-%') as atestados_ficticios
), checked as (
 select r.*, not schema_de_teste_presente and usuarios_ficticios=0 and perfis_ficticios=0
  and locais_ficticios=0 and checklists_ficticios=0 and reviews_ficticios=0 and recursos_ficticios=0
  and lotes_ficticios=0 and fotos_ficticias=0 and contribuicoes_ficticias=0 and pontos_ficticios=0
  and conquistas_ficticias=0 and buckets_ficticios=0 and objetos_ficticios=0 and politicas_auxiliares=0
  and digests_ficticios=0 and atestados_ficticios=0 as limpo from remaining r
)
select case when limpo then 'LIMPEZA_CONFIRMADA' else 'FALHA_HA_RESIDUOS' end as status,
 c.*, 'Limpeza não comprova aprovação da suíte; guardar também seu resultado integral.' as observacao
 from checked c;
