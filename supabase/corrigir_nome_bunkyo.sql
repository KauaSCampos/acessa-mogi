-- Somente no SQL Editor do projeto de testes vqllpgthqkgzmfzsrkku.
-- Primeiro execute a consulta abaixo. O Google Place ID observado no Moto G31
-- para Bunkyo Centro Esportivo foi cruzado com este UUID no catálogo de testes.
select e.id as establishment_uuid, e.google_place_id, e.name, e.address,
       count(p.id) as fotos_publicadas
from public.establishments e
left join public.establishment_photos p on p.establishment_id = e.id and p.published_at is not null
where e.id = 'cf1070c7-3d2e-48c7-8be3-ecb3b9d4e3be'::uuid
  and e.google_place_id = 'ChIJLfuOCRh2zpQRlncj7UNEgdw'
group by e.id;

-- Execute este bloco separadamente após conferir o resultado da consulta.
do $$
declare
  confirmed_uuid uuid := 'cf1070c7-3d2e-48c7-8be3-ecb3b9d4e3be'::uuid;
  confirmed_google_id text := 'ChIJLfuOCRh2zpQRlncj7UNEgdw';
begin
  update public.establishments
     set name = 'Bunkyo Centro Esportivo'
   where id = confirmed_uuid
     and google_place_id = confirmed_google_id
     and name = 'Local Google Places';
  if not found then
    raise exception 'Nenhum registro genérico corresponde aos identificadores informados';
  end if;
end $$;
