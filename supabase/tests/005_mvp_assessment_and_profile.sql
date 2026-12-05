-- Run after the incremental MVP migration. All fixtures are rolled back.
begin;

insert into auth.users(id,email,aud,role) values
 ('ada19500-0000-4000-8000-000000000001','mvp-assessment-a@example.invalid','authenticated','authenticated'),
 ('ada19500-0000-4000-8000-000000000002','mvp-assessment-b@example.invalid','authenticated','authenticated');
insert into public.establishments(id,name,category_id,category_label,address,neighborhood,google_place_id) values
 ('ada19500-0000-4000-8000-000000000003','Fixture MVP','food','Alimentação','Rua de teste','Bairro de teste','mvp-test-place');
insert into public.establishment_features values
 ('ada19500-0000-4000-8000-000000000003','ramp',true),
 ('ada19500-0000-4000-8000-000000000003','accessible-bathroom',false);

set local role authenticated;
select set_config('request.jwt.claim.sub','ada19500-0000-4000-8000-000000000001',true);
select set_config('request.jwt.claims','{"sub":"ada19500-0000-4000-8000-000000000001","role":"authenticated"}',true);

do $$
declare
  place constant uuid := 'ada19500-0000-4000-8000-000000000003';
  assessment constant uuid := 'ada19500-0000-4000-8000-000000000004';
  digest constant text := repeat('a',64);
begin
  perform public.save_my_profile('Novo nome','NN','@mvp.teste',array['motor','visual']);
  begin
    perform public.save_my_profile('Alteração inválida','AI',null,array['inexistente']);
    raise exception 'O perfil aceitou uma preferência inválida';
  exception when foreign_key_violation then null;
  end;
  if not exists(select 1 from public.profiles where id=auth.uid() and name='Novo nome')
    or (select count(*) from public.user_accessibility_needs where user_id=auth.uid()) <> 2 then
    raise exception 'Perfil e preferências devem ser atômicos';
  end if;

  begin
    perform public.save_assessment_with_attachments(assessment,place,array['ramp'],'Observação',null,array[digest]);
    raise exception 'A operação aceitou um arquivo ausente';
  exception when raise_exception then
    if sqlerrm <> 'Anexo indisponível' then raise; end if;
  end;
  if exists(select 1 from public.assessments where id=assessment) then
    raise exception 'Uma tentativa com arquivo ausente criou avaliação';
  end if;

  insert into storage.objects(bucket_id,name)
    values('assessment-photos',auth.uid()::text || '/' || assessment::text || '/' || digest);
  perform public.save_assessment_with_attachments(assessment,place,array['ramp'],'Observação',null,array[digest]);
  perform public.save_assessment_with_attachments(assessment,place,array['ramp'],'Observação',null,array[digest]);
  perform public.save_assessment_with_attachments(assessment,place,array['ramp','elevator'],'Revisão',1,array[digest]);
  if (select count(*) from public.assessment_attachments where assessment_id=assessment) <> 1
    or (select total_points from public.my_statistics) <> 50
    or (select total_photos from public.my_statistics) <> 0
    or (select count(*) from public.my_history where assessment_id=assessment and comment='Revisão' and checklist_score=17) <> 1 then
    raise exception 'Persistência, deduplicação, Histórico ou pontos incorretos';
  end if;

  if (select count(*) from public.google_place_features(array['mvp-test-place','inexistente']) where present) <> 1
    or (select count(*) from public.google_place_features(array['mvp-test-place']) where not present) <> 1 then
    raise exception 'O catálogo deve retornar apenas recursos com dado explícito';
  end if;
end $$;

select set_config('request.jwt.claim.sub','ada19500-0000-4000-8000-000000000002',true);
select set_config('request.jwt.claims','{"sub":"ada19500-0000-4000-8000-000000000002","role":"authenticated"}',true);
do $$
begin
  if exists(select 1 from public.assessment_attachments)
     or exists(select 1 from storage.objects where bucket_id='assessment-photos')
     or exists(select 1 from public.profiles where username='@mvp.teste') then
    raise exception 'Dados privados visíveis para outra conta';
  end if;
  begin
    insert into storage.objects(bucket_id,name) values
      ('assessment-photos','ada19500-0000-4000-8000-000000000001/ada19500-0000-4000-8000-000000000004/' || repeat('b',64));
    raise exception 'Upload aceito no caminho de outra conta';
  exception when insufficient_privilege then null;
  end;
end $$;

rollback;
select 'ACESSA_MVP_SQL_OK';
