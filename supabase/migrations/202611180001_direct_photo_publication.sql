-- Aplicar exclusivamente em vqllpgthqkgzmfzsrkku, após a migration manual já instalada.
begin;

-- Mantém a guarda do ledger, agora vinculada à publicação e à contribuição corretas.
create or replace function acessa_private.validate_point_source() returns trigger
language plpgsql security definer set search_path='' as $$
begin
 if TG_OP='UPDATE' then raise exception 'Transação de pontos é imutável'; end if;
 if NEW.photo_id is not null and (NEW.amount<>10 or not exists (
  select 1 from public.establishment_photos p
  join public.contributions c on c.id=NEW.contribution_id and c.kind='photo'
   and c.photo_batch_id=p.batch_id and c.user_id=p.user_id and c.establishment_id=p.establishment_id
  where p.id=NEW.photo_id and p.published_at is not null
   and p.user_id=NEW.user_id and p.establishment_id=NEW.establishment_id
   and p.batch_id=NEW.photo_batch_id
 )) then raise exception 'Lançamento de fotografia inválido'; end if;
 return NEW;
end $$;

create function acessa_private.publish_uploaded_photos(p_batch_id uuid,p_owner uuid,p_legacy_photo uuid)
returns uuid language plpgsql security definer set search_path='' as $$
declare b public.photo_batches; p public.establishment_photos; o storage.objects; cid uuid; n integer:=0;
begin
 perform 1 from public.profiles where id=p_owner for update;
 if not found then raise exception 'Perfil inexistente'; end if;
 select * into b from public.photo_batches where id=p_batch_id and user_id=p_owner for update;
 if not found then raise exception 'Lote não encontrado ou não autorizado'; end if;
 if p_legacy_photo is null and b.submitted_at is not null then return b.id; end if;
 if p_legacy_photo is not null and b.submitted_at is null then raise exception 'Lote antigo não enviado'; end if;
 for p in select * from public.establishment_photos
  where batch_id=b.id and (p_legacy_photo is null or id=p_legacy_photo) order by id for update loop
  n:=n+1;
  if p.published_at is not null and p_legacy_photo is not null then continue; end if;
  if p.hidden or (p_legacy_photo is not null and p.moderation_status<>'PENDING') or p.user_id<>b.user_id
    or p.establishment_id<>b.establishment_id or p.object_path<>p.id::text then
   raise exception 'Fotografia inválida para publicação';
  end if;
  select * into o from storage.objects where bucket_id='establishment-photos' and name=p.object_path for share;
  if not found or o.owner_id is distinct from p_owner::text
    or coalesce((o.metadata->>'size')::bigint,0) not between 1 and 10485760
    or coalesce(o.metadata->>'mimetype','') not in ('image/jpeg','image/png','image/webp') then
   raise exception 'Upload ausente ou inválido';
  end if;
  -- Valor de compatibilidade com a restrição das fotos já cadastradas.
  update public.establishment_photos set published_at=now(),moderation_status='APPROVED',
   mime_type=o.metadata->>'mimetype',byte_size=(o.metadata->>'size')::bigint where id=p.id;
  insert into public.contributions(user_id,establishment_id,kind,photo_batch_id)
   values(b.user_id,b.establishment_id,'photo',b.id) on conflict(photo_batch_id) do nothing;
  select id into strict cid from public.contributions where photo_batch_id=b.id;
  insert into public.point_transactions(user_id,establishment_id,contribution_id,photo_id,photo_batch_id,amount)
   values(b.user_id,b.establishment_id,cid,p.id,b.id,10);
 end loop;
 if n=0 then raise exception 'Lote vazio ou fotografia ausente'; end if;
 update public.photo_batches set submitted_at=coalesce(submitted_at,now()) where id=b.id;
 return b.id;
end $$;
revoke all on function acessa_private.publish_uploaded_photos(uuid,uuid,uuid) from public,anon,authenticated,service_role;

create or replace function public.finalize_photo_batch(p_id uuid) returns uuid
language sql security definer set search_path='' as $$
 select acessa_private.publish_uploaded_photos(p_id,acessa_private.lock_current_user(),null)
$$;
comment on function public.finalize_photo_batch(uuid) is 'Publica o lote válido, a contribuição e o crédito em uma transação.';

-- Recuperação única de registros antigos explicitamente conferidos pelo operador.
create function public.publish_legacy_photo(p_id uuid,p_establishment_id uuid,p_google_place_id text)
returns uuid language plpgsql security definer set search_path='' as $$
declare p public.establishment_photos;
begin
 if session_user not in ('postgres','supabase_admin') then raise exception 'Somente administrador do banco'; end if;
 select f.* into strict p from public.establishment_photos f
 join public.establishments e on e.id=f.establishment_id
 where f.id=p_id and e.id=p_establishment_id and e.google_place_id=p_google_place_id;
 perform acessa_private.publish_uploaded_photos(p.batch_id,p.user_id,p.id);
 return p.id;
end $$;
revoke all on function public.publish_legacy_photo(uuid,uuid,text) from public,anon,authenticated,service_role;

create or replace function acessa_private.can_upload_photo(path text) returns boolean
language sql stable security definer set search_path='' as $$
 select exists(select 1 from public.establishment_photos p
  join public.photo_batches b on b.id=p.batch_id
  where p.object_path=path and p.user_id=auth.uid() and b.submitted_at is null
    and p.published_at is null and not p.hidden);
$$;
create or replace function acessa_private.can_read_photo(path text) returns boolean
language sql stable security definer set search_path='' as $$
 select exists(select 1 from public.establishment_photos p where p.object_path=path
  and (p.user_id=auth.uid() or (p.published_at is not null and not p.hidden)));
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
  and p.published_at is not null and not p.hidden
 order by (p.category_id='Entrada / Rampa') desc,p.published_at desc,p.id desc limit p_limit offset p_offset;
end $$;
drop function public.attest_photo_content(uuid,uuid,text,text,bigint,text);
drop function public.moderate_photo(uuid,text,text,text,text);
drop view public.admin_pending_photos;
notify pgrst, 'reload schema';
commit;

