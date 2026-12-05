-- Executar somente em banco LOCAL com schema inicial + proposta etapa 3.
begin;
do $$ declare first_id uuid; second_id uuid; begin
 if has_function_privilege('anon','public.resolve_google_place(text)','execute') then
   raise exception 'anon não pode resolver associações';
 end if;
 if has_table_privilege('authenticated','public.establishments','insert') then
   raise exception 'Android não pode criar estabelecimentos';
 end if;
 if has_table_privilege('authenticated','public.establishments','update') then
   raise exception 'Android não pode alterar associações';
 end if;
 if has_function_privilege('authenticated','public.register_verified_google_place(text)','execute') then
   raise exception 'Registro exige backend confiável';
 end if;
 if has_function_privilege('anon','public.google_place_summaries(text[])','execute') then
   raise exception 'Resumo exige autenticação';
 end if;
 first_id=public.register_verified_google_place('local_fixture_google_place');
 second_id=public.register_verified_google_place('local_fixture_google_place');
 if first_id<>second_id then raise exception 'Associação não idempotente'; end if;
 if public.resolve_google_place('local_fixture_google_place') is not null then
   raise exception 'Consulta sem JWT não pode resolver local';
 end if;
end $$;
rollback;
