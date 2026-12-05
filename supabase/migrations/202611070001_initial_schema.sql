-- ACESSA MOGI / etapa 4.1. Revisar antes de executar no SQL Editor como postgres.
-- PostgreSQL 15+ / Supabase. Executar o arquivo inteiro, uma vez, em projeto vazio.
-- Sem fixtures, credenciais, chamadas de rede ou alterações no Android.
-- SQL Editor: projeto DESCARTÁVEL, papel postgres; colar TODO o arquivo e Run.
-- Procedimento: supabase/SQL_EDITOR_GUIDE.md. Não executar no projeto principal.
begin;
-- Preservar grants/roles internos do Supabase. As políticas restritivas abaixo
-- isolam somente o bucket da aplicação, mesmo existindo políticas permissivas.
do $$ begin
 if current_user<>'postgres' then
  raise exception 'Executar a migração no SQL Editor com o papel postgres';
 end if;
 if current_setting('server_version_num')::integer<150000 then
  raise exception 'Esta migração exige PostgreSQL 15+';
 end if;
 if not exists(select 1 from information_schema.columns where table_schema='storage'
   and table_name='objects' and column_name='version') or not exists
  (select 1 from information_schema.columns where table_schema='storage'
   and table_name='objects' and column_name='owner_id') then
  raise exception 'Schema de Storage incompatível: exige objects.version e owner_id';
 end if;
 if not exists(select 1 from pg_class c join pg_namespace n on n.oid=c.relnamespace
   where n.nspname='storage' and c.relname='objects' and c.relrowsecurity) then
  raise exception 'Storage exige RLS habilitada em storage.objects';
 end if;
 if not exists(select 1 from pg_class c join pg_namespace n on n.oid=c.relnamespace
   where n.nspname='storage' and c.relname='buckets' and c.relrowsecurity) then
  raise exception 'Storage exige RLS habilitada em storage.buckets';
 end if;
end $$;
create schema acessa_private;
revoke all on schema acessa_private from public, anon, authenticated;
grant usage on schema acessa_private to authenticated;
revoke create on schema public from public,anon,authenticated;

create table public.accessibility_needs (
  id text primary key, label text not null
);
insert into public.accessibility_needs values
 ('motor','Deficiência Motora'),('visual','Deficiência Visual'),('auditory','Deficiência Auditiva');

-- Perfil privado; não replica email, senha ou tokens de auth.users.
create table public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  name text not null default '', initials text not null default '',
  username text unique, created_at timestamptz not null default now(),
  check (username is null or username ~ '^@[a-zA-Z0-9._]{3,40}$')
);
create table public.user_accessibility_needs (
  user_id uuid not null references public.profiles(id) on delete cascade,
  need_id text not null references public.accessibility_needs(id),
  primary key(user_id,need_id)
);
create index user_needs_need_idx on public.user_accessibility_needs(need_id);

create table public.place_categories (
  id text primary key, label text not null
);
-- 'all' é filtro de UI, não categoria de estabelecimento.
insert into public.place_categories values ('food','Alimentação'),('health','Saúde'),
 ('shopping','Compras'),('bank','Banco'),('pharmacy','Farmácia'),
 ('education','Educação'),('government','Serviços');
create table public.establishments (
  id uuid primary key default gen_random_uuid(),
  name text not null check(btrim(name) <> ''),
  category_id text not null references public.place_categories(id),
  category_label text not null, address text not null, neighborhood text not null,
  city text not null default 'Mogi das Cruzes', state text not null default 'SP',
  latitude double precision check(latitude between -90 and 90),
  longitude double precision check(longitude between -180 and 180),
  map_x integer, map_y integer, cover_url text,
  hours text not null default '', phone text not null default '',
  description text not null default '', is_verified boolean not null default false,
  curated_score integer check(curated_score between 0 and 100),
  curated_ratings_count integer check(curated_ratings_count>=0),
  created_at timestamptz not null default now(),
  check ((latitude is null) = (longitude is null)),
  check ((map_x is null) = (map_y is null))
);
create index establishments_category_idx on public.establishments(category_id);
create index establishments_neighborhood_idx on public.establishments(neighborhood);
create index establishments_search_idx on public.establishments using gin
 (to_tsvector('portuguese',name || ' ' || neighborhood));

create table public.checklist_sections (
  id text primary key, title text not null, icon text not null,
  color text not null, position integer not null unique
);
insert into public.checklist_sections values
 ('access','Acesso e Entrada','DoorOpen','#1A73E8',1),
 ('circulation','Circulação Interna','MoveHorizontal','#1565C0',2),
 ('sanitation','Sanitários','Bath','#0288D1',3),
 ('communication','Comunicação Visual e Auditiva','MessageSquare','#34A853',4),
 ('tech','Tecnologia Assistiva','Headphones','#7B1FA2',5);
create table public.accessibility_criteria (
  id text primary key, feature_key text not null unique, label text not null,
  section_id text not null references public.checklist_sections(id),
  position integer not null unique
);
insert into public.accessibility_criteria values
 ('ramp','ramp','Rampa de acesso','access',1),
 ('wide-entrance','wideEntrance','Entrada larga (mín. 80cm)','access',2),
 ('tactile-floor','tactileFloor','Piso tátil de alerta','access',3),
 ('accessible-parking','accessibleParking','Vaga de estacionamento acessível','access',4),
 ('no-stairs','noStairs','Sem degraus na entrada','access',5),
 ('elevator','elevator','Elevador acessível','circulation',6),
 ('accessible-bathroom','accessibleBathroom','Banheiro adaptado (PCD)','sanitation',7),
 ('braille','braille','Informações em Braille','communication',8),
 ('libras','libras','Atendimento em Libras','communication',9),
 ('visual-alert','visualAlert','Alertas visuais (sirene luminosa)','communication',10),
 ('audio-description','audioDescription','Descrição de áudio','communication',11),
 ('induction-loop','inductionLoop','Loop de indução magnética','tech',12);
create index criteria_section_idx on public.accessibility_criteria(section_id);
-- Recursos declarados/curados, independentes das respostas individuais.
-- Não há regra no Figma para consolidar respostas em recursos do local.
create table public.establishment_features (
  establishment_id uuid not null references public.establishments(id) on delete cascade,
  criterion_id text not null references public.accessibility_criteria(id),
  present boolean not null, primary key(establishment_id,criterion_id)
);
create index features_criterion_idx on public.establishment_features(criterion_id,present);

create table public.assessments (
  id uuid primary key, user_id uuid not null references public.profiles(id) on delete cascade,
  establishment_id uuid not null references public.establishments(id),
  note text not null default '', score integer not null check(score between 0 and 100),
  verified boolean not null default false, revision integer not null default 1 check(revision>0),
  created_at timestamptz not null default now(), updated_at timestamptz not null default now(),
  -- Decisão técnica anti-farming para revisão: um checklist remunerado por usuário/local.
  -- Revisões mantêm o mesmo ID e não geram outra recompensa.
  unique(user_id,establishment_id), unique(id,user_id,establishment_id)
);
create index assessments_place_idx on public.assessments(establishment_id,created_at desc);
create table public.assessment_answers (
  assessment_id uuid not null references public.assessments(id) on delete cascade,
  criterion_id text not null references public.accessibility_criteria(id),
  present boolean not null, primary key(assessment_id,criterion_id)
);
create index answers_criterion_idx on public.assessment_answers(criterion_id);

-- Avaliações escritas originais são independentes: notas 90/74 etc. não são
-- resultados possíveis do checklist de 12 itens. Não inventar conversão.
create table public.community_reviews (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  establishment_id uuid not null references public.establishments(id),
  comment text not null check(btrim(comment) <> ''),
  score integer not null check(score between 0 and 100),
  public_name text not null, public_initials text not null,
  shared_need_id text references public.accessibility_needs(id),
  verified boolean not null default false, created_at timestamptz not null default now(),
  unique(user_id,establishment_id), unique(id,user_id,establishment_id)
);
create index reviews_place_idx on public.community_reviews(establishment_id,created_at desc);
create index reviews_need_idx on public.community_reviews(shared_need_id);

create table public.photo_categories (id text primary key, position integer not null unique);
insert into public.photo_categories values ('Entrada / Rampa',1),('Elevador',2),
 ('Banheiro',3),('Estacionamento',4),('Piso Tátil',5),('Corredor',6),('Sinalização',7),('Outro',8);
create table public.photo_batches (
  id uuid primary key, user_id uuid not null references public.profiles(id) on delete cascade,
  establishment_id uuid not null references public.establishments(id),
  created_at timestamptz not null default now(), submitted_at timestamptz,
  unique(id,user_id,establishment_id)
);
create index batches_user_idx on public.photo_batches(user_id,created_at desc);
create index batches_place_idx on public.photo_batches(establishment_id);
create table public.establishment_photos (
  id uuid primary key, batch_id uuid not null, user_id uuid not null,
  establishment_id uuid not null,
  category_id text not null references public.photo_categories(id), caption text not null,
  object_path text not null unique, mime_type text, byte_size bigint check(byte_size > 0),
  published_at timestamptz, hidden boolean not null default false,
  foreign key(batch_id,user_id,establishment_id)
    references public.photo_batches(id,user_id,establishment_id) on delete cascade,
  unique(id,user_id,establishment_id,batch_id),
  check(object_path = id::text),
  check ((published_at is null and mime_type is null and byte_size is null)
    or (published_at is not null and mime_type in ('image/jpeg','image/png','image/webp')
        and mime_type is not null and byte_size is not null and byte_size between 1 and 10485760))
);
create index photos_place_idx on public.establishment_photos(establishment_id,published_at desc);
create index photos_batch_idx on public.establishment_photos(batch_id);
create index photos_user_idx on public.establishment_photos(user_id);
create index photos_category_idx on public.establishment_photos(category_id);

-- Atestado somente por backend que baixa e decodifica o objeto real. Nunca
-- aceitar hash enviado pelo aplicativo nem derivar prova do metadata do upload.
create table acessa_private.photo_verifications (
  photo_id uuid primary key references public.establishment_photos(id) on delete cascade,
  storage_object_id uuid not null, storage_version text not null,
  content_sha256 text not null check(content_sha256 ~ '^[0-9a-f]{64}$'),
  byte_size bigint not null check(byte_size between 1 and 10485760),
  mime_type text not null check(mime_type in ('image/jpeg','image/png','image/webp')),
  verified_at timestamptz not null default now()
);
-- Tombstone global: persiste após ocultação/exclusão da foto/conta. Só contém
-- digest não reversível e referência anulável; não contém identificador pessoal.
create table acessa_private.rewarded_photo_content (
  content_sha256 text primary key check(content_sha256 ~ '^[0-9a-f]{64}$'),
  photo_id uuid unique references public.establishment_photos(id) on delete set null,
  rewarded_at timestamptz not null default now()
);
alter table acessa_private.photo_verifications enable row level security;
alter table acessa_private.rewarded_photo_content enable row level security;
revoke all on acessa_private.photo_verifications,acessa_private.rewarded_photo_content
 from public,anon,authenticated,service_role;

create table public.contributions (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  establishment_id uuid not null references public.establishments(id),
  kind text not null check(kind in ('checklist','photo','review')),
  assessment_id uuid unique references public.assessments(id) on delete cascade,
  photo_batch_id uuid unique references public.photo_batches(id) on delete cascade,
  review_id uuid unique references public.community_reviews(id) on delete cascade,
  created_at timestamptz not null default now(),
  check ((kind='checklist' and assessment_id is not null and photo_batch_id is null and review_id is null)
    or (kind='photo' and photo_batch_id is not null and assessment_id is null and review_id is null)
    or (kind='review' and review_id is not null and assessment_id is null and photo_batch_id is null)),
  unique(id,user_id,establishment_id,assessment_id),
  unique(id,user_id,establishment_id,photo_batch_id),
  foreign key(assessment_id,user_id,establishment_id)
    references public.assessments(id,user_id,establishment_id) on delete cascade,
  foreign key(photo_batch_id,user_id,establishment_id)
    references public.photo_batches(id,user_id,establishment_id) on delete cascade,
  foreign key(review_id,user_id,establishment_id)
    references public.community_reviews(id,user_id,establishment_id) on delete cascade
);
create index contributions_user_idx on public.contributions(user_id,created_at desc);
create index contributions_place_idx on public.contributions(establishment_id);
create table public.point_transactions (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  establishment_id uuid not null references public.establishments(id),
  contribution_id uuid not null references public.contributions(id) on delete cascade,
  assessment_id uuid unique references public.assessments(id) on delete cascade,
  photo_id uuid unique references public.establishment_photos(id) on delete cascade,
  photo_batch_id uuid,
  amount integer not null, created_at timestamptz not null default now(),
  check ((assessment_id is not null and photo_id is null and photo_batch_id is null and amount=50)
      or (photo_id is not null and photo_batch_id is not null and assessment_id is null and amount=10)),
  foreign key(contribution_id,user_id,establishment_id,assessment_id)
    references public.contributions(id,user_id,establishment_id,assessment_id) on delete cascade,
  foreign key(contribution_id,user_id,establishment_id,photo_batch_id)
    references public.contributions(id,user_id,establishment_id,photo_batch_id) on delete cascade,
  foreign key(photo_id,user_id,establishment_id,photo_batch_id)
    references public.establishment_photos(id,user_id,establishment_id,batch_id) on delete cascade
);
create index points_user_idx on public.point_transactions(user_id);
create index points_contribution_idx on public.point_transactions(contribution_id);
create index points_place_idx on public.point_transactions(establishment_id);
create index points_batch_idx on public.point_transactions(photo_batch_id);

-- Nenhum nível/limiar de pontos está definido na referência; catálogo vazio.
create table public.levels (
  id text primary key, label text not null, minimum_points bigint not null unique check(minimum_points>=0),
  rule_source text not null
);
create table public.achievements (
  id text primary key, label text not null, emoji text not null, color text not null,
  assessment_threshold integer check(assessment_threshold>0), rule_source text
);
insert into public.achievements values
 ('b1','Avaliador Bronze','🥉','#CD7F32',null,null),
 ('b2','Top Contribuidor','⭐','#F9AB00',null,null),
 ('b3','Verificado','✅','#34A853',null,null),
 ('gold','Avaliador Ouro','🏆','#F9AB00',50,'HistoryScreen.tsx: 35/50 avaliações');
create table public.user_achievements (
  user_id uuid not null references public.profiles(id) on delete cascade,
  achievement_id text not null references public.achievements(id),
  unlocked_at timestamptz not null default now(), primary key(user_id,achievement_id)
);
create index user_achievements_achievement_idx on public.user_achievements(achievement_id);

-- Validação diferida: nenhuma transação pode deixar checklist incompleto ou nota adulterada.
create function acessa_private.validate_assessment() returns trigger
language plpgsql security definer set search_path = '' as $$
declare aid uuid; old_id uuid; new_id uuid; n integer; yes_count integer; stored_score integer;
begin
  if TG_TABLE_NAME='assessments' then
    if TG_OP<>'INSERT' then old_id:=OLD.id; end if;
    if TG_OP<>'DELETE' then new_id:=NEW.id; end if;
  else
    if TG_OP<>'INSERT' then old_id:=OLD.assessment_id; end if;
    if TG_OP<>'DELETE' then new_id:=NEW.assessment_id; end if;
  end if;
  foreach aid in array array[old_id,new_id] loop
  select score into stored_score from public.assessments where id=aid;
  if not found then continue; end if;
  select count(*), count(*) filter(where present) into n,yes_count
    from public.assessment_answers where assessment_id=aid;
  if n<>12 or stored_score<>round(yes_count*100.0/12)::integer then
    raise exception 'Checklist exige 12 respostas e nota calculada entre 0 e 100';
  end if;
  end loop;
  return null;
end $$;
create constraint trigger assessment_integrity after insert or update on public.assessments
 deferrable initially deferred for each row execute function acessa_private.validate_assessment();
create constraint trigger answers_integrity after insert or update or delete on public.assessment_answers
 deferrable initially deferred for each row execute function acessa_private.validate_assessment();

create function acessa_private.validate_point_source() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  if TG_OP='UPDATE' then raise exception 'Transação de pontos é imutável'; end if;
  if NEW.photo_id is not null and not exists (
    select 1 from public.establishment_photos p
      join acessa_private.photo_verifications v on v.photo_id=p.id
      join acessa_private.rewarded_photo_content r on r.photo_id=p.id and r.content_sha256=v.content_sha256
    where p.id=NEW.photo_id and p.published_at is not null
      and p.user_id=NEW.user_id and p.establishment_id=NEW.establishment_id
      and p.batch_id=NEW.photo_batch_id
  ) then raise exception 'Foto sem publicação e prova de conteúdo exclusiva'; end if;
  return NEW;
end $$;
create trigger point_source_guard before insert or update on public.point_transactions
 for each row execute function acessa_private.validate_point_source();

create function acessa_private.lock_current_user() returns uuid
language plpgsql security definer set search_path = '' as $$
declare uid uuid := auth.uid();
begin
 if uid is null then raise exception 'Autenticação obrigatória'; end if;
 perform 1 from public.profiles where id=uid for update;
 if not found then raise exception 'Perfil inexistente'; end if;
 return uid;
end $$;
create function acessa_private.selected_count(selected text[]) returns integer
language plpgsql stable set search_path = '' as $$
declare n integer;
begin
 if selected is null then raise exception 'Critérios inválidos'; end if;
 select count(distinct x) into n from unnest(selected) x;
 -- Array vazio explícito representa os 12 critérios respondidos negativamente.
 -- NULL continua inválido: não confundir ausência de payload com nota zero.
 if n<>cardinality(selected) or exists
  (select 1 from unnest(selected) x where x is null or not exists
   (select 1 from public.accessibility_criteria c where c.id=x)) then
   raise exception 'Critérios inválidos ou repetidos';
 end if;
 return n;
end $$;

create function acessa_private.create_profile() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  insert into public.profiles(id) values(NEW.id) on conflict do nothing;
  return NEW;
end $$;
create trigger acessa_auth_user_created after insert on auth.users
 for each row execute function acessa_private.create_profile();
insert into public.profiles(id) select id from auth.users on conflict do nothing;

create function acessa_private.unlock_achievements(uid uuid) returns void
language sql security definer set search_path = '' as $$
 insert into public.user_achievements(user_id,achievement_id)
 select uid,a.id from public.achievements a
 where a.assessment_threshold is not null and a.assessment_threshold <=
  (select count(*) from public.assessments where user_id=uid)
 on conflict do nothing;
$$;

-- Idempotência: mesmo ID e mesmo conteúdo => mesmo resultado; ID reusado com
-- conteúdo diferente => erro. IDs diferentes para o mesmo usuário/local => erro.
create function public.submit_assessment(p_id uuid,p_establishment_id uuid,p_selected text[],p_note text default '')
returns uuid language plpgsql security definer set search_path = '' as $$
declare uid uuid; old_row public.assessments; cid uuid; n integer;
begin
  uid:=acessa_private.lock_current_user();
  if p_id is null or p_establishment_id is null or p_note is null then raise exception 'Parâmetros inválidos'; end if;
  n:=acessa_private.selected_count(p_selected);
  select * into old_row from public.assessments where id=p_id;
  if found then
    if old_row.user_id<>uid or old_row.establishment_id<>p_establishment_id or old_row.note<>p_note
      or exists(select 1 from public.assessment_answers where assessment_id=p_id
                 and present is distinct from (criterion_id=any(p_selected))) then
      raise exception 'ID já utilizado com outro conteúdo';
    end if;
    return p_id;
  end if;
  insert into public.assessments(id,user_id,establishment_id,note,score)
   values(p_id,uid,p_establishment_id,p_note,round(n*100.0/12)::integer);
  insert into public.assessment_answers select p_id,id,id=any(p_selected) from public.accessibility_criteria;
  insert into public.contributions(user_id,establishment_id,kind,assessment_id)
   values(uid,p_establishment_id,'checklist',p_id) returning id into cid;
  insert into public.point_transactions(user_id,establishment_id,contribution_id,assessment_id,amount)
    values(uid,p_establishment_id,cid,p_id,50);
  perform acessa_private.unlock_achievements(uid);
  return p_id;
end $$;

-- Edição explícita com controle de versão: não cria contribuição nem pontos.
-- Retry com o conteúdo já salvo retorna a revisão atual sem mutação.
create function public.update_assessment(p_id uuid,p_selected text[],p_note text,p_expected_revision integer)
returns integer language plpgsql security definer set search_path = '' as $$
declare uid uuid; a public.assessments; n integer;
begin
  uid:=acessa_private.lock_current_user();
  if p_note is null or p_expected_revision is null then raise exception 'Parâmetros inválidos'; end if;
  n:=acessa_private.selected_count(p_selected);
  select * into a from public.assessments where id=p_id and user_id=uid for update;
  if not found then raise exception 'Avaliação não encontrada ou não autorizada'; end if;
  if a.note=p_note and not exists(select 1 from public.assessment_answers
    where assessment_id=p_id and present is distinct from (criterion_id=any(p_selected))) then
    return a.revision;
  end if;
  if a.revision<>p_expected_revision then raise exception 'Conflito de revisão'; end if;
  update public.assessment_answers set present=criterion_id=any(p_selected) where assessment_id=p_id;
  update public.assessments set note=p_note,score=round(n*100.0/12)::integer,
    revision=revision+1,updated_at=now(),verified=false where id=p_id returning revision into n;
  return n;
end $$;

create function public.edit_assessment_note(p_id uuid,p_note text) returns void
language plpgsql security definer set search_path = '' as $$
declare uid uuid;
begin
  uid:=acessa_private.lock_current_user();
  if p_note is null then raise exception 'Observação inválida'; end if;
  perform 1 from public.assessments where id=p_id and user_id=uid;
  if not found then raise exception 'Avaliação não encontrada ou não autorizada'; end if;
  update public.assessments set note=p_note,updated_at=now(),revision=revision+1,verified=false
    where id=p_id and note is distinct from p_note;
end $$;

-- Manifesto fechado antes do upload; lista JSON [{id, category, caption}].
create function public.prepare_photo_batch(p_id uuid,p_establishment_id uuid,p_photos jsonb)
returns uuid language plpgsql security definer set search_path = '' as $$
declare uid uuid; item jsonb; existing public.photo_batches; expected jsonb; actual jsonb;
begin
  uid:=acessa_private.lock_current_user();
  if p_id is null or p_establishment_id is null or p_photos is null or jsonb_typeof(p_photos)<>'array' then raise exception 'Manifesto inválido'; end if;
  if jsonb_array_length(p_photos)=0 then raise exception 'Lote vazio'; end if;
  select * into existing from public.photo_batches where id=p_id;
  if found then
    if existing.user_id<>uid or existing.establishment_id<>p_establishment_id then raise exception 'Lote não autorizado'; end if;
    select jsonb_agg(jsonb_build_object('id',(x->>'id')::uuid,'category',x->>'category',
      'caption',coalesce(nullif(x->>'caption',''),x->>'category')) order by (x->>'id')::uuid)
      into expected from jsonb_array_elements(p_photos) x;
    select jsonb_agg(jsonb_build_object('id',id,'category',category_id,'caption',caption) order by id)
      into actual from public.establishment_photos where batch_id=p_id;
    if expected is distinct from actual then raise exception 'Lote já possui outro manifesto'; end if;
    return p_id;
  end if;
  insert into public.photo_batches(id,user_id,establishment_id) values(p_id,uid,p_establishment_id);
  for item in select value from jsonb_array_elements(p_photos) loop
    insert into public.establishment_photos(id,batch_id,user_id,establishment_id,category_id,caption,object_path)
     values((item->>'id')::uuid,p_id,uid,p_establishment_id,item->>'category',
      coalesce(nullif(item->>'caption',''),item->>'category'),((item->>'id')::uuid)::text);
  end loop;
  return p_id;
end $$;

-- RPC exclusiva de service_role. O backend deve baixar os bytes pela API,
-- decodificar/orientar a imagem e calcular SHA-256 de largura/altura + pixels
-- RGBA canônicos. Mesmo conteúdo com outro nome/EXIF não ganha outra recompensa.
-- Versão do objeto é observada ANTES do download e confirmada aqui (anti-TOCTOU).
create function public.attest_photo_content(p_photo_id uuid,p_storage_object_id uuid,p_storage_version text,
 p_content_sha256 text,p_byte_size bigint,p_mime_type text)
returns void language plpgsql security definer set search_path = '' as $$
declare photo public.establishment_photos; obj storage.objects; v acessa_private.photo_verifications;
begin
  if coalesce(auth.role(),'')<>'service_role' then raise exception 'Verificador confiável obrigatório'; end if;
  if p_content_sha256 is null or p_content_sha256 !~ '^[0-9a-f]{64}$'
    or p_storage_version is null or p_byte_size is null or p_byte_size not between 1 and 10485760
    or p_mime_type is null or p_mime_type not in ('image/jpeg','image/png','image/webp') then
    raise exception 'Atestado inválido';
  end if;
  select * into photo from public.establishment_photos where id=p_photo_id;
  if not found then raise exception 'Foto inexistente'; end if;
  perform 1 from public.profiles where id=photo.user_id for update;
  select * into photo from public.establishment_photos where id=p_photo_id for update;
  if not found then raise exception 'Foto inexistente'; end if;
  select * into obj from storage.objects where bucket_id='establishment-photos'
    and name=photo.object_path for share;
  if not found then raise exception 'Objeto inexistente'; end if;
  if obj.id is distinct from p_storage_object_id or obj.version is distinct from p_storage_version
    or obj.owner_id is distinct from photo.user_id::text
    or (obj.metadata->>'size')::bigint is distinct from p_byte_size
    or (obj.metadata->>'mimetype') is distinct from p_mime_type then
    raise exception 'Objeto/versão/metadados divergem do atestado';
  end if;
  select * into v from acessa_private.photo_verifications where photo_id=p_photo_id;
  if found then
    if row(v.storage_object_id,v.storage_version,v.content_sha256,v.byte_size,v.mime_type)
      is distinct from row(p_storage_object_id,p_storage_version,p_content_sha256,p_byte_size,p_mime_type) then
      raise exception 'Atestado imutável';
    end if;
    return;
  end if;
  insert into acessa_private.photo_verifications(photo_id,storage_object_id,storage_version,content_sha256,byte_size,mime_type)
   values(p_photo_id,p_storage_object_id,p_storage_version,p_content_sha256,p_byte_size,p_mime_type);
end $$;

-- Só publica/remunera após upload, atestado confiável e reserva de digest global.
create function public.finalize_photo_batch(p_id uuid) returns uuid
language plpgsql security definer set search_path = '' as $$
declare uid uuid; batch public.photo_batches; photo public.establishment_photos;
 obj storage.objects; v acessa_private.photo_verifications; cid uuid; n integer := 0;
begin
  uid:=acessa_private.lock_current_user();
  select * into batch from public.photo_batches where id=p_id and user_id=uid for update;
  if not found then raise exception 'Lote não encontrado ou não autorizado'; end if;
  if batch.submitted_at is not null then return p_id; end if;
  -- Ordenação global de digests evita deadlock entre lotes de usuários diferentes.
  for photo in select p.* from public.establishment_photos p left join acessa_private.photo_verifications pv
    on pv.photo_id=p.id where p.batch_id=p_id order by pv.content_sha256,p.id for update of p loop
    select * into obj from storage.objects where bucket_id='establishment-photos'
      and name=photo.object_path for share;
    if not found then raise exception 'Upload ainda não concluído: %',photo.id; end if;
    if obj.owner_id is distinct from uid::text or
       coalesce((obj.metadata->>'size')::bigint,0) not between 1 and 10485760 or
       (obj.metadata->>'mimetype') is null or
       (obj.metadata->>'mimetype') not in ('image/jpeg','image/png','image/webp') then
      raise exception 'Objeto inválido ou proprietário incorreto: %',photo.id;
    end if;
    select * into v from acessa_private.photo_verifications where photo_id=photo.id for share;
    if not found then raise exception 'Foto aguardando verificação confiável de conteúdo'; end if;
    if v.storage_object_id is distinct from obj.id or v.storage_version is distinct from obj.version
      or v.byte_size is distinct from (obj.metadata->>'size')::bigint
      or v.mime_type is distinct from (obj.metadata->>'mimetype') then
      raise exception 'Objeto alterado após verificação';
    end if;
    begin
      insert into acessa_private.rewarded_photo_content(content_sha256,photo_id) values(v.content_sha256,photo.id);
    exception when unique_violation then
      raise exception 'Conteúdo fotográfico já remunerado';
    end;
    update public.establishment_photos set published_at=now(),
      mime_type=obj.metadata->>'mimetype',byte_size=(obj.metadata->>'size')::bigint where id=photo.id;
    n := n+1;
  end loop;
  if n=0 then raise exception 'Lote vazio'; end if;
  insert into public.contributions(user_id,establishment_id,kind,photo_batch_id)
    values(uid,batch.establishment_id,'photo',p_id) returning id into cid;
  insert into public.point_transactions(user_id,establishment_id,contribution_id,photo_id,photo_batch_id,amount)
    select uid,batch.establishment_id,cid,id,p_id,10 from public.establishment_photos where batch_id=p_id;
  update public.photo_batches set submitted_at=now() where id=p_id;
  return p_id;
end $$;

create function public.edit_photo(p_id uuid,p_category text,p_caption text,p_hidden boolean default false)
returns void language plpgsql security definer set search_path = '' as $$
declare uid uuid;
begin
  uid:=acessa_private.lock_current_user();
  if p_category is null or p_hidden is null then raise exception 'Parâmetros inválidos'; end if;
  update public.establishment_photos set category_id=p_category,
    caption=coalesce(nullif(p_caption,''),p_category),hidden=p_hidden
    where id=p_id and user_id=uid;
  if not found then raise exception 'Foto não encontrada ou não autorizada'; end if;
end $$;

-- Figma só possui fixture de +20 em review; nenhum fluxo de envio/validação.
-- Comentário pode ser publicado, mas nenhuma recompensa é presumida.
-- Nome público é escolhido explicitamente; necessidade compartilhada é opcional.
create function public.submit_community_review(p_id uuid,p_establishment_id uuid,p_comment text,
 p_score integer,p_public_name text,p_public_initials text,p_shared_need text default null)
returns uuid language plpgsql security definer set search_path = '' as $$
declare uid uuid; r public.community_reviews;
begin
  uid:=acessa_private.lock_current_user();
  if p_id is null or p_establishment_id is null or p_comment is null or p_score is null
    or p_public_name is null or p_public_initials is null then raise exception 'Parâmetros inválidos'; end if;
  select * into r from public.community_reviews where id=p_id;
  if found then
    if r.user_id<>uid or r.establishment_id<>p_establishment_id or r.comment<>p_comment or r.score<>p_score
      or r.public_name<>p_public_name or r.public_initials<>p_public_initials
      or r.shared_need_id is distinct from p_shared_need then raise exception 'ID já utilizado'; end if;
    return p_id;
  end if;
  insert into public.community_reviews(id,user_id,establishment_id,comment,score,public_name,public_initials,shared_need_id)
    values(p_id,uid,p_establishment_id,p_comment,p_score,p_public_name,p_public_initials,p_shared_need);
  insert into public.contributions(user_id,establishment_id,kind,review_id)
    values(uid,p_establishment_id,'review',p_id);
  return p_id;
end $$;

-- Views com privilégios do chamador: respeitam RLS das tabelas de origem.
create view public.my_statistics with (security_invoker=true) as
 select p.id as user_id,p.created_at as member_since,
 (select count(*) from public.assessments a where a.user_id=p.id) as total_assessments,
 (select count(*) from public.assessments a where a.user_id=p.id and a.verified) as verified_ratings,
 coalesce((select round(100.0 * count(*) filter(where a.verified) / nullif(count(*),0))
   from public.assessments a where a.user_id=p.id),0) as assessment_accuracy_percent,
 (select count(*) from public.contributions c where c.user_id=p.id) as total_contributions,
 (select count(*) from public.establishment_photos f where f.user_id=p.id and f.published_at is not null) as total_photos,
 coalesce((select sum(t.amount) from public.point_transactions t where t.user_id=p.id),0) as total_points,
 (select l.id from public.levels l where l.minimum_points<=coalesce(
    (select sum(t.amount) from public.point_transactions t where t.user_id=p.id),0)
    order by l.minimum_points desc limit 1) as level_id
 from public.profiles p where p.id=auth.uid();
create view public.my_achievement_progress with (security_invoker=true) as
 select a.*,u.unlocked_at,
 case when a.assessment_threshold is not null then
  (select count(*) from public.assessments s where s.user_id=auth.uid()) end as current_assessments
 from public.achievements a left join public.user_achievements u
 on u.achievement_id=a.id and u.user_id=auth.uid();
create view public.my_history with (security_invoker=true) as
 select c.*,e.name as establishment_name,e.category_label,a.score as checklist_score,
 coalesce(a.note,r.comment) as comment,coalesce(a.verified,r.verified,false) as verified,
 (select count(*) from public.establishment_photos f where f.batch_id=c.photo_batch_id and f.published_at is not null) as photos_count,
 coalesce((select sum(t.amount) from public.point_transactions t where t.contribution_id=c.id),0) as points,
 r.score as written_review_score
 from public.contributions c join public.establishments e on e.id=c.establishment_id
 left join public.assessments a on a.id=c.assessment_id
 left join public.community_reviews r on r.id=c.review_id where c.user_id=auth.uid();
-- Nenhuma média/consenso de estabelecimentos é presumida a partir dos mocks.
-- Acesso público às estatísticas individuais do local não expõe perfis pessoais.
create function public.establishment_assessment_statistics(p_establishment_id uuid)
returns table(total_ratings bigint,mean_checklist_score numeric)
language sql stable security definer set search_path = '' as $$
 select count(*),round(avg(score),2) from public.assessments where establishment_id=p_establishment_id;
$$;
comment on function public.establishment_assessment_statistics(uuid) is
 'Média aritmética informativa; não substitui o score curado do protótipo nem define consenso de recursos.';

-- Projeções públicas explícitas: nunca retornar user_id, perfil, necessidades
-- privadas, observação privada de checklist, lote ou metadados de Storage.
create function public.list_public_assessments(p_establishment_id uuid,p_limit integer default 20,p_offset integer default 0)
returns table(id uuid,establishment_id uuid,score integer,verified boolean,created_at timestamptz,
 updated_at timestamptz,answers jsonb)
language plpgsql stable security definer set search_path = '' as $$
begin
 if p_establishment_id is null or p_limit is null or p_limit not between 1 and 100
   or p_offset is null or p_offset<0 then raise exception 'Paginação inválida'; end if;
 return query select a.id,a.establishment_id,a.score,a.verified,a.created_at,a.updated_at,
  (select jsonb_object_agg(x.criterion_id,x.present) from public.assessment_answers x where x.assessment_id=a.id)
  from public.assessments a where a.establishment_id=p_establishment_id
  order by a.created_at desc,a.id limit p_limit offset p_offset;
end $$;
create function public.list_public_reviews(p_establishment_id uuid,p_limit integer default 20,p_offset integer default 0)
returns table(id uuid,establishment_id uuid,score integer,comment text,public_name text,
 public_initials text,shared_need_id text,verified boolean,created_at timestamptz)
language plpgsql stable security definer set search_path = '' as $$
begin
 if p_establishment_id is null or p_limit is null or p_limit not between 1 and 100
   or p_offset is null or p_offset<0 then raise exception 'Paginação inválida'; end if;
 return query select r.id,r.establishment_id,r.score,r.comment,r.public_name,r.public_initials,
  r.shared_need_id,r.verified,r.created_at from public.community_reviews r
  where r.establishment_id=p_establishment_id order by r.created_at desc,r.id limit p_limit offset p_offset;
end $$;
create function public.list_public_photos(p_establishment_id uuid,p_limit integer default 20,p_offset integer default 0)
returns table(id uuid,establishment_id uuid,category_id text,caption text,object_path text,published_at timestamptz)
language plpgsql stable security definer set search_path = '' as $$
begin
 if p_establishment_id is null or p_limit is null or p_limit not between 1 and 100
   or p_offset is null or p_offset<0 then raise exception 'Paginação inválida'; end if;
 return query select p.id,p.establishment_id,p.category_id,p.caption,p.object_path,p.published_at
  from public.establishment_photos p where p.establishment_id=p_establishment_id
   and p.published_at is not null and not p.hidden
  order by p.published_at desc,p.id limit p_limit offset p_offset;
end $$;

-- RLS + grants explícitos; nenhuma gravação direta em pontos/histórico/conquistas.
do $$
declare t text;
begin
 foreach t in array array['accessibility_needs','profiles','user_accessibility_needs','place_categories',
  'establishments','checklist_sections','accessibility_criteria','establishment_features','assessments',
  'assessment_answers','community_reviews','photo_categories','photo_batches','establishment_photos',
  'contributions','point_transactions','levels','achievements','user_achievements'] loop
   execute format('alter table public.%I enable row level security',t);
   execute format('revoke all on public.%I from public, anon, authenticated, service_role',t);
   execute format('grant select on public.%I to authenticated',t);
 end loop;
 foreach t in array array['accessibility_needs','place_categories','establishments','checklist_sections',
  'accessibility_criteria','establishment_features','photo_categories','levels','achievements'] loop
   execute format('grant select on public.%I to anon',t);
   execute format('create policy catalog_read on public.%I for select to anon, authenticated using (true)',t);
 end loop;
 foreach t in array array['profiles','user_accessibility_needs','photo_batches','contributions',
  'point_transactions','user_achievements'] loop
   execute format('create policy owner_read on public.%I for select to authenticated using (%I = (select auth.uid()))',
     t,case when t='profiles' then 'id' else 'user_id' end);
 end loop;
end $$;
grant update(name,initials,username) on public.profiles to authenticated;
create policy profile_edit on public.profiles for update to authenticated
 using(id=(select auth.uid())) with check(id=(select auth.uid()));
grant insert,delete on public.user_accessibility_needs to authenticated;
create policy needs_insert on public.user_accessibility_needs for insert to authenticated
 with check(user_id=(select auth.uid()));
create policy needs_delete on public.user_accessibility_needs for delete to authenticated
 using(user_id=(select auth.uid()));
create policy assessments_read on public.assessments for select to authenticated
 using(user_id=(select auth.uid()));
create policy answers_read on public.assessment_answers for select to authenticated using
 (exists(select 1 from public.assessments a where a.id=assessment_id and a.user_id=(select auth.uid())));
create policy reviews_read on public.community_reviews for select to authenticated using(user_id=(select auth.uid()));
create policy photos_read on public.establishment_photos for select to authenticated using(user_id=(select auth.uid()));
revoke all on public.my_statistics,public.my_history,public.my_achievement_progress from public,anon,authenticated,service_role;
grant select on public.my_statistics,public.my_history,public.my_achievement_progress to authenticated;

-- Bucket privado; download pela API autenticada/signed URL, nunca URL pública.
-- Limite técnico de 10 MiB e tipos seguros para renderização (não são gamificação).
insert into storage.buckets(id,name,public,file_size_limit,allowed_mime_types)
 values('establishment-photos','establishment-photos',false,10485760,
  array['image/jpeg','image/png','image/webp']);
create function acessa_private.can_upload_photo(path text) returns boolean
language sql stable security definer set search_path = '' as $$
 select exists(select 1 from public.establishment_photos p join public.photo_batches b on b.id=p.batch_id
  where p.object_path=path and p.user_id=auth.uid() and b.submitted_at is null and p.published_at is null);
$$;
create function acessa_private.can_read_photo(path text) returns boolean
language sql stable security definer set search_path = '' as $$
 select exists(select 1 from public.establishment_photos p where p.object_path=path
  and (p.user_id=auth.uid() or (p.published_at is not null and not p.hidden)));
$$;
-- Permissões positivas exclusivamente para upload reservado e leitura autorizada.
create policy acessa_photo_upload on storage.objects for insert to authenticated with check
 (bucket_id='establishment-photos' and owner_id=(select auth.uid()::text)
  and acessa_private.can_upload_photo(name));
create policy acessa_photo_download on storage.objects for select to authenticated using
 (bucket_id='establishment-photos' and acessa_private.can_read_photo(name));
-- Guardas RESTRICTIVE combinam por AND com permissivas, sem revogar grants
-- globais do Storage nem impedir operações em buckets de outras funcionalidades.
create policy acessa_photo_insert_guard on storage.objects as restrictive for insert to authenticated
 with check(bucket_id<>'establishment-photos' or
  (owner_id=(select auth.uid()::text) and acessa_private.can_upload_photo(name)));
create policy acessa_photo_select_guard on storage.objects as restrictive for select to authenticated
 using(bucket_id<>'establishment-photos' or acessa_private.can_read_photo(name));
create policy acessa_photo_anon_select_guard on storage.objects as restrictive for select to anon
 using(bucket_id<>'establishment-photos');
create policy acessa_photo_anon_insert_guard on storage.objects as restrictive for insert to anon
 with check(bucket_id<>'establishment-photos');
create policy acessa_photo_update_guard on storage.objects as restrictive for update to anon,authenticated
 using(bucket_id<>'establishment-photos') with check(bucket_id<>'establishment-photos');
create policy acessa_photo_delete_guard on storage.objects as restrictive for delete to anon,authenticated
 using(bucket_id<>'establishment-photos');
create policy acessa_bucket_insert_guard on storage.buckets as restrictive for insert to anon,authenticated
 with check(id<>'establishment-photos');
create policy acessa_bucket_update_guard on storage.buckets as restrictive for update to anon,authenticated
 using(id<>'establishment-photos') with check(id<>'establishment-photos');
create policy acessa_bucket_delete_guard on storage.buckets as restrictive for delete to anon,authenticated
 using(id<>'establishment-photos');

-- Revogar EXECUTE padrão inclusive das funções internas SECURITY DEFINER.
do $$
declare f record;
begin
 for f in select p.oid::regprocedure as signature from pg_proc p join pg_namespace n on n.oid=p.pronamespace
  where n.nspname='acessa_private' or (n.nspname='public' and p.proname in
   ('submit_assessment','update_assessment','edit_assessment_note','prepare_photo_batch','finalize_photo_batch',
    'edit_photo','submit_community_review','establishment_assessment_statistics','attest_photo_content',
    'list_public_assessments','list_public_reviews','list_public_photos')) loop
  execute format('revoke all on function %s from public, anon, authenticated, service_role',f.signature);
 end loop;
end $$;
grant execute on function public.submit_assessment(uuid,uuid,text[],text),
 public.update_assessment(uuid,text[],text,integer),
 public.edit_assessment_note(uuid,text),public.prepare_photo_batch(uuid,uuid,jsonb),
 public.finalize_photo_batch(uuid),public.edit_photo(uuid,text,text,boolean),
 public.submit_community_review(uuid,uuid,text,integer,text,text,text) to authenticated;
grant execute on function public.establishment_assessment_statistics(uuid) to anon,authenticated;
grant execute on function public.list_public_assessments(uuid,integer,integer),
 public.list_public_reviews(uuid,integer,integer),public.list_public_photos(uuid,integer,integer) to anon,authenticated;
grant execute on function public.attest_photo_content(uuid,uuid,text,text,bigint,text) to service_role;
grant select on public.establishment_photos,public.photo_batches to service_role;
-- Importação administrativa via backend seguro: sem privilégios de pontuação,
-- conquistas ou perfis. BYPASSRLS é atributo padrão do service_role do Supabase.
grant select,insert,update on public.establishments,public.establishment_features to service_role;
grant select on public.place_categories,public.checklist_sections,public.accessibility_criteria to service_role;
grant execute on function acessa_private.can_upload_photo(text),acessa_private.can_read_photo(text) to authenticated;

comment on table public.levels is 'Vazio até definição das regras originais de níveis; não inferir limiares.';
comment on table public.achievements is 'NULL no limiar significa regra desconhecida: sem desbloqueio automático.';
comment on table public.point_transactions is 'Ledger gerado exclusivamente pelas RPCs; 50/checklist, 10/objeto confirmado.';
notify pgrst, 'reload schema';
commit;

-- Resultado de instalação, não aprovação dos testes. SELECT após COMMIT mantém
-- um resultado legível no editor. Não executar apenas este trecho isoladamente.
select 'MIGRACAO_INSTALADA_TESTES_PENDENTES' as status,
 current_database() as banco, current_user as papel,
 current_setting('server_version') as postgres_version,
 (select count(*) from public.accessibility_criteria) as criterios,
 (select not public from storage.buckets where id='establishment-photos') as bucket_privado;
