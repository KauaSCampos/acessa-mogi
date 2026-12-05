-- Aplicar somente no projeto descartável vqllpgthqkgzmfzsrkku.
-- Pré-requisitos: migrations inicial e Google Places. Não apaga tabelas/dados.
begin;
do $$ begin
 if not exists(select 1 from storage.buckets where id='establishment-photos' and not public
  and file_size_limit=10485760
  and allowed_mime_types @> array['image/jpeg','image/png','image/webp']::text[]
  and allowed_mime_types <@ array['image/jpeg','image/png','image/webp']::text[]) then
  raise exception 'Bucket establishment-photos exige PRIVADO, 10 MiB e JPEG/PNG/WebP';
 end if;
end $$;

alter table public.establishment_photos
 add column moderation_status text not null default 'PENDING'
   check(moderation_status in ('PENDING','APPROVED','REJECTED')),
 add column moderated_at timestamptz,
 add column moderation_note text not null default '' check(length(moderation_note)<=2000);
-- Publicações anteriores já passaram pelo fluxo confiável da migration inicial.
update public.establishment_photos set moderation_status='APPROVED',moderated_at=published_at
 where published_at is not null;
alter table public.establishment_photos add constraint photo_publication_requires_approval
 check((moderation_status='APPROVED')=(published_at is not null));
create index photos_pending_moderation_idx on public.establishment_photos(batch_id,id)
 where moderation_status='PENDING';
revoke insert,update,delete on public.establishment_photos,public.photo_batches from anon,authenticated;

-- Finalizar agora significa ENVIAR PARA REVISÃO, nunca publicar ou creditar.
create or replace function public.finalize_photo_batch(p_id uuid) returns uuid
language plpgsql security definer set search_path='' as $$
declare uid uuid; batch public.photo_batches; photo public.establishment_photos; obj storage.objects; n integer:=0;
begin
 uid:=acessa_private.lock_current_user();
 select * into batch from public.photo_batches where id=p_id and user_id=uid for update;
 if not found then raise exception 'Lote não encontrado ou não autorizado'; end if;
 if batch.submitted_at is not null then return p_id; end if;
 for photo in select * from public.establishment_photos where batch_id=p_id order by id for update loop
  select * into obj from storage.objects where bucket_id='establishment-photos' and name=photo.object_path for share;
  if not found or obj.owner_id is distinct from uid::text
   or coalesce((obj.metadata->>'size')::bigint,0) not between 1 and 10485760
   or coalesce(obj.metadata->>'mimetype','') not in ('image/jpeg','image/png','image/webp') then
   raise exception 'Upload ausente ou inválido';
  end if;
  if photo.moderation_status<>'PENDING' then raise exception 'Estado de revisão inválido'; end if;
  n:=n+1;
 end loop;
 if n=0 then raise exception 'Lote vazio'; end if;
 update public.photo_batches set submitted_at=now() where id=p_id;
 return p_id;
end $$;

-- Conteúdo/categoria ficam congelados após envio; não alterar o que foi revisado.
create or replace function public.edit_photo(p_id uuid,p_category text,p_caption text,p_hidden boolean default false)
returns void language plpgsql security definer set search_path='' as $$
declare uid uuid;
begin
 uid:=acessa_private.lock_current_user();
 if p_category is null or p_hidden is null then raise exception 'Parâmetros inválidos'; end if;
 update public.establishment_photos p set category_id=p_category,
  caption=coalesce(nullif(p_caption,''),p_category),hidden=p_hidden
 where p.id=p_id and p.user_id=uid and exists(
  select 1 from public.photo_batches b where b.id=p.batch_id and b.submitted_at is null);
 if not found then raise exception 'Foto enviada não pode ser editada'; end if;
end $$;

create or replace function acessa_private.can_upload_photo(path text) returns boolean
language sql stable security definer set search_path='' as $$
 select exists(select 1 from public.establishment_photos p join public.photo_batches b on b.id=p.batch_id
  where p.object_path=path and p.user_id=auth.uid() and b.submitted_at is null
   and p.moderation_status='PENDING' and p.published_at is null);
$$;
create or replace function acessa_private.can_read_photo(path text) returns boolean
language sql stable security definer set search_path='' as $$
 select exists(select 1 from public.establishment_photos p where p.object_path=path
  and (p.user_id=auth.uid() or (p.moderation_status='APPROVED' and p.published_at is not null and not p.hidden)));
$$;
create or replace function public.list_public_photos(p_establishment_id uuid,p_limit integer default 20,p_offset integer default 0)
returns table(id uuid,establishment_id uuid,category_id text,caption text,object_path text,published_at timestamptz)
language plpgsql stable security definer set search_path='' as $$
begin
 if p_establishment_id is null or p_limit is null or p_limit not between 1 and 100 or p_offset is null or p_offset<0 then
  raise exception 'Paginação inválida';
 end if;
 return query select p.id,p.establishment_id,p.category_id,p.caption,p.object_path,p.published_at
 from public.establishment_photos p where p.establishment_id=p_establishment_id
  and p.moderation_status='APPROVED' and p.published_at is not null and not p.hidden
 order by (p.category_id='Entrada / Rampa') desc,p.published_at desc,p.id desc limit p_limit offset p_offset;
end $$;

-- Somente o operador do SQL Editor. Sem grant para API/service_role/app.
create function public.list_my_photo_statuses(p_establishment_id uuid)
returns table(id uuid,moderation_status text,category_id text,caption text)
language plpgsql stable security definer set search_path='' as $$
begin
 if auth.uid() is null then raise exception 'Autenticação obrigatória'; end if;
 return query select p.id,p.moderation_status,p.category_id,p.caption
 from public.establishment_photos p join public.photo_batches b on b.id=p.batch_id
 where p.user_id=auth.uid() and p.establishment_id=p_establishment_id and b.submitted_at is not null
 order by b.submitted_at desc,p.id;
end $$;
revoke all on function public.list_my_photo_statuses(uuid) from public,anon,authenticated,service_role;
grant execute on function public.list_my_photo_statuses(uuid) to authenticated;

-- Somente o operador do SQL Editor. Sem grant para API/service_role/app.
-- O digest vem do utilitário LOCAL do administrador que decodifica o objeto baixado.
-- Nunca aceitar digest fornecido pelo aplicativo do autor da foto.
create function public.moderate_photo(p_photo_id uuid,p_decision text,
 p_storage_version text default null,p_content_sha256 text default null,p_note text default '')
returns uuid language plpgsql security definer set search_path='' as $$
declare photo public.establishment_photos; obj storage.objects; proof acessa_private.photo_verifications;
 cid uuid; owner_uuid uuid;
begin
 if session_user not in ('postgres','supabase_admin') then raise exception 'Somente administrador do banco'; end if;
 if p_photo_id is null or p_decision is null or p_decision not in ('APPROVED','REJECTED')
  or p_note is null or length(p_note)>2000 then raise exception 'Decisão inválida'; end if;
 select user_id into owner_uuid from public.establishment_photos where id=p_photo_id;
 if not found then raise exception 'Foto inexistente'; end if;
 -- Mesma ordem de locks usada pelas RPCs iniciais: perfil, lote, foto, Storage.
 perform 1 from public.profiles where id=owner_uuid for update;
 perform 1 from public.photo_batches b join public.establishment_photos p on p.batch_id=b.id
  where p.id=p_photo_id and b.submitted_at is not null for update of b;
 if not found then raise exception 'Lote ainda não enviado'; end if;
 select * into photo from public.establishment_photos where id=p_photo_id for update;
 if photo.moderation_status=p_decision then
  if p_decision='APPROVED' and not exists(select 1 from acessa_private.photo_verifications v
   where v.photo_id=photo.id and v.content_sha256=p_content_sha256 and v.storage_version=p_storage_version) then
   raise exception 'Aprovação já registrada com outra prova';
  end if;
  return photo.id;
 end if;
 if photo.moderation_status<>'PENDING' then raise exception 'Decisão final já registrada'; end if;
 if p_decision='REJECTED' then
  update public.establishment_photos set moderation_status='REJECTED',moderated_at=now(),moderation_note=p_note where id=photo.id;
  return photo.id;
 end if;
 if p_content_sha256 is null or p_content_sha256 !~ '^[0-9a-f]{64}$' or p_storage_version is null then
  raise exception 'Revisão e digest confiável obrigatórios';
 end if;
 select * into obj from storage.objects where bucket_id='establishment-photos' and name=photo.object_path for share;
 if not found or obj.owner_id is distinct from photo.user_id::text or obj.version is distinct from p_storage_version
  or coalesce((obj.metadata->>'size')::bigint,0) not between 1 and 10485760
  or coalesce(obj.metadata->>'mimetype','') not in ('image/jpeg','image/png','image/webp') then
  raise exception 'Objeto/versão inválidos; baixar e revisar novamente';
 end if;
 select * into proof from acessa_private.photo_verifications where photo_id=photo.id;
 if found and row(proof.storage_object_id,proof.storage_version,proof.content_sha256,proof.byte_size,proof.mime_type)
  is distinct from row(obj.id,obj.version,p_content_sha256,(obj.metadata->>'size')::bigint,obj.metadata->>'mimetype') then
  raise exception 'Prova de conteúdo imutável';
 end if;
 insert into acessa_private.photo_verifications(photo_id,storage_object_id,storage_version,content_sha256,byte_size,mime_type)
  values(photo.id,obj.id,obj.version,p_content_sha256,(obj.metadata->>'size')::bigint,obj.metadata->>'mimetype')
  on conflict(photo_id) do nothing;
 -- Reserva global e ledger preservam a regra de 10 pontos e a proteção anterior.
 begin
  insert into acessa_private.rewarded_photo_content(content_sha256,photo_id) values(p_content_sha256,photo.id);
 exception when unique_violation then raise exception 'Conteúdo fotográfico já remunerado'; end;
 update public.establishment_photos set moderation_status='APPROVED',moderated_at=now(),moderation_note=p_note,
  published_at=now(),mime_type=obj.metadata->>'mimetype',byte_size=(obj.metadata->>'size')::bigint where id=photo.id;
 insert into public.contributions(user_id,establishment_id,kind,photo_batch_id)
  values(photo.user_id,photo.establishment_id,'photo',photo.batch_id)
  on conflict(photo_batch_id) do nothing;
 select id into cid from public.contributions where photo_batch_id=photo.batch_id;
 insert into public.point_transactions(user_id,establishment_id,contribution_id,photo_id,photo_batch_id,amount)
  values(photo.user_id,photo.establishment_id,cid,photo.id,photo.batch_id,10);
 return photo.id;
end $$;
revoke all on function public.moderate_photo(uuid,text,text,text,text) from public,anon,authenticated,service_role;

-- Somente SQL Editor pode consultar a fila com metadados privados de Storage.
create view public.admin_pending_photos with(security_invoker=true) as
 select p.id,p.user_id,p.establishment_id,e.name as establishment_name,e.google_place_id,p.category_id,p.caption,
  p.object_path,p.moderation_status,b.submitted_at,o.version as storage_version,
  o.metadata->>'mimetype' as mime_type,o.metadata->>'size' as byte_size
 from public.establishment_photos p join public.photo_batches b on b.id=p.batch_id
 join public.establishments e on e.id=p.establishment_id
 left join storage.objects o on o.bucket_id='establishment-photos' and o.name=p.object_path
 where p.moderation_status='PENDING' and b.submitted_at is not null;
revoke all on public.admin_pending_photos from public,anon,authenticated,service_role;

-- CREATE OR REPLACE mantém os grants das funções já existentes.
comment on function public.finalize_photo_batch(uuid) is 'Envia lote para revisão PENDING; zero pontos até aprovação manual.';
comment on function public.moderate_photo(uuid,text,text,text,text) is 'Somente SQL Editor; revisão humana + digest RGBA confiável, aprovação e 10 pontos idempotentes.';
commit;
