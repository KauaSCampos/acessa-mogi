-- Somente leitura/validações; executado pelo runner antes da suíte no projeto
-- descartável. A conexão já exige verify-full e identifica o projeto no login.
do $$ begin
 if current_user<>'postgres' then
  raise exception 'PREFLIGHT: esperado papel postgres; obtido %',current_user;
 end if;
 if to_regclass('public.assessments') is null or to_regclass('public.point_transactions') is null
  or to_regprocedure('public.update_assessment(uuid,text[],text,integer)') is null then
  raise exception 'PREFLIGHT: migração ausente/incompleta neste projeto; nenhum teste foi iniciado';
 end if;
 if to_regnamespace('acessa_test') is not null then
  raise exception 'PREFLIGHT: acessa_test já existe; verificar resíduos antes de executar a suíte, sem apagar automaticamente';
 end if;
end $$;
select 'PREFLIGHT_PSQL_OK' as status,current_user as papel,
 current_setting('server_version') as postgres_version;
