begin;
grant update (name, initials, username) on table public.profiles to authenticated;

-- Private attachments. Their lifecycle is independent of published establishment photos.
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('assessment-photos', 'assessment-photos', false, 10485760,
        array['image/jpeg','image/png','image/webp']);

create table public.assessment_attachments (
  assessment_id uuid not null,
  user_id uuid not null,
  establishment_id uuid not null,
  digest text not null check (digest ~ '^[0-9a-f]{64}$'),
  created_at timestamptz not null default now(),
  primary key (assessment_id, digest),
  foreign key (assessment_id, user_id, establishment_id)
    references public.assessments(id, user_id, establishment_id) on delete cascade
);
alter table public.assessment_attachments enable row level security;
revoke all on public.assessment_attachments from public, anon, authenticated;
grant select on public.assessment_attachments to authenticated;
create policy assessment_attachment_owner on public.assessment_attachments for select to authenticated
  using (user_id = (select auth.uid()));

create policy assessment_photo_upload on storage.objects for insert to authenticated
  with check (bucket_id = 'assessment-photos' and split_part(name, '/', 1) = (select auth.uid())::text
    and name ~ '^[0-9a-f-]{36}/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/[0-9a-f]{64}$');
create policy assessment_photo_read on storage.objects for select to authenticated
  using (bucket_id = 'assessment-photos' and split_part(name, '/', 1) = (select auth.uid())::text);
create policy assessment_photo_insert_guard on storage.objects as restrictive for insert to anon, authenticated
  with check (bucket_id <> 'assessment-photos' or
    (split_part(name, '/', 1) = (select auth.uid())::text
     and name ~ '^[0-9a-f-]{36}/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/[0-9a-f]{64}$'));
create policy assessment_photo_read_guard on storage.objects as restrictive for select to anon, authenticated
  using (bucket_id <> 'assessment-photos' or split_part(name, '/', 1) = (select auth.uid())::text);
create policy assessment_photo_update_guard on storage.objects as restrictive for update to anon, authenticated
  using (bucket_id <> 'assessment-photos') with check (bucket_id <> 'assessment-photos');
create policy assessment_photo_delete_guard on storage.objects as restrictive for delete to anon, authenticated
  using (bucket_id <> 'assessment-photos');
create policy assessment_bucket_insert_guard on storage.buckets as restrictive for insert to anon, authenticated
  with check (id <> 'assessment-photos');
create policy assessment_bucket_update_guard on storage.buckets as restrictive for update to anon, authenticated
  using (id <> 'assessment-photos') with check (id <> 'assessment-photos');
create policy assessment_bucket_delete_guard on storage.buckets as restrictive for delete to anon, authenticated
  using (id <> 'assessment-photos');

create function public.save_assessment_with_attachments(
  p_id uuid, p_establishment_id uuid, p_selected text[], p_note text,
  p_expected_revision integer, p_digests text[]
) returns uuid language plpgsql security definer set search_path = '' as $$
declare uid uuid;
begin
  uid := acessa_private.lock_current_user();
  if p_id is null or p_establishment_id is null or p_digests is null
     or cardinality(p_digests) not between 1 and 6
     or exists (select 1 from unnest(p_digests) d where d is null or d !~ '^[0-9a-f]{64}$') then
    raise exception 'Anexos inválidos';
  end if;
  if exists (
    select 1 from unnest(p_digests) d where not exists (
      select 1 from storage.objects o where o.bucket_id = 'assessment-photos'
        and o.name = uid::text || '/' || p_id::text || '/' || d
    )
  ) then
    raise exception 'Anexo indisponível';
  end if;
  if p_expected_revision is null then
    perform public.submit_assessment(p_id, p_establishment_id, p_selected, p_note);
  else
    perform 1 from public.assessments
      where id = p_id and user_id = uid and establishment_id = p_establishment_id;
    if not found then raise exception 'Avaliação indisponível' using errcode = '42501'; end if;
    perform public.update_assessment(p_id, p_selected, p_note, p_expected_revision);
  end if;
  if (select count(*) from (
    select digest from public.assessment_attachments where assessment_id = p_id
    union select unnest(p_digests)
  ) attachments) > 6 then
    raise exception 'Limite de anexos excedido';
  end if;
  insert into public.assessment_attachments(assessment_id, user_id, establishment_id, digest)
    select p_id, uid, p_establishment_id, d from unnest(p_digests) d
    on conflict do nothing;
  return p_id;
end $$;
revoke all on function public.save_assessment_with_attachments(uuid,uuid,text[],text,integer,text[]) from public, anon;
grant execute on function public.save_assessment_with_attachments(uuid,uuid,text[],text,integer,text[]) to authenticated;

create function public.save_my_profile(p_name text, p_initials text, p_username text, p_needs text[])
returns uuid language plpgsql security invoker set search_path = '' as $$
declare uid uuid := auth.uid();
begin
  if uid is null then raise exception 'Sessão necessária' using errcode = '42501'; end if;
  if p_name is null or btrim(p_name) = '' or p_needs is null then
    raise exception 'Perfil inválido';
  end if;
  update public.profiles set name = btrim(p_name), initials = p_initials, username = p_username
    where id = uid;
  if not found then raise exception 'Perfil indisponível' using errcode = '42501'; end if;
  insert into public.user_accessibility_needs(user_id, need_id)
    select uid, need_id from unnest(p_needs) need_id on conflict do nothing;
  delete from public.user_accessibility_needs where user_id = uid and not (need_id = any(p_needs));
  return uid;
end $$;
revoke all on function public.save_my_profile(text,text,text,text[]) from public, anon;
grant execute on function public.save_my_profile(text,text,text,text[]) to authenticated;

-- Only explicitly catalogued criteria are eligible for filtering.
create function public.google_place_features(p_place_ids text[])
returns table(place_id text, feature_key text, present boolean)
language plpgsql stable security invoker set search_path = '' as $$
begin
  if cardinality(p_place_ids) > 20 then raise exception 'Locais em excesso'; end if;
  return query
    select e.google_place_id, c.feature_key, f.present
      from public.establishments e
      join public.establishment_features f on f.establishment_id = e.id
      join public.accessibility_criteria c on c.id = f.criterion_id
      where e.google_place_id = any(p_place_ids);
end $$;
revoke all on function public.google_place_features(text[]) from public, anon;
grant execute on function public.google_place_features(text[]) to authenticated;

commit;
