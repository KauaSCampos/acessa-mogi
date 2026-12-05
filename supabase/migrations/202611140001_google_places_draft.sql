-- ETAPA 3 — PROPOSTA SOMENTE. Não executar remotamente sem autorização.
begin;
alter table public.establishments add column google_place_id text unique
 check (google_place_id is null or (length(google_place_id) between 1 and 255 and google_place_id !~ '[[:space:]]'));
alter table public.establishments alter column category_id drop not null;
alter table public.establishments add constraint establishments_category_source
 check(category_id is not null or google_place_id is not null);
-- Nenhum INSERT/UPDATE é concedido ao Android. Associação só por backend confiável,
-- após validar o Place ID no Google, sem persistir conteúdo público do Google.
create function public.resolve_google_place(p_place_id text) returns uuid
language sql stable security definer set search_path = '' as $$
 select e.id from public.establishments e
 where e.google_place_id = p_place_id and auth.uid() is not null
$$;
revoke all on function public.resolve_google_place(text) from public, anon;
grant execute on function public.resolve_google_place(text) to authenticated;
create function public.google_place_accessibility(p_place_id text)
returns table(score integer, ratings bigint)
language sql stable security definer set search_path = '' as $$
 select round(avg(a.score))::integer, count(a.id)
 from public.establishments e left join public.assessments a on a.establishment_id=e.id
 where e.google_place_id=p_place_id and auth.uid() is not null
$$;
revoke all on function public.google_place_accessibility(text) from public, anon;
grant execute on function public.google_place_accessibility(text) to authenticated;
-- Only the Edge Function can reserve a lookup and register a Google-verified ID.
create function public.google_place_summaries(p_place_ids text[])
returns table(place_id text, internal_id uuid, score integer, ratings bigint)
language plpgsql stable security definer set search_path = '' as $$
begin
 if cardinality(p_place_ids)>20 then raise exception 'too many places'; end if;
 return query select e.google_place_id,e.id,round(avg(a.score))::integer,count(a.id)
 from public.establishments e left join public.assessments a on a.establishment_id=e.id
 where e.google_place_id=any(p_place_ids) and auth.uid() is not null group by e.id;
end $$;
revoke all on function public.google_place_summaries(text[]) from public,anon;
grant execute on function public.google_place_summaries(text[]) to authenticated;
create table public.google_place_lookup_budget (
 user_id uuid not null references auth.users(id) on delete cascade,
 lookup_day date not null, lookups integer not null check(lookups between 1 and 20),
 primary key(user_id,lookup_day)
);
alter table public.google_place_lookup_budget enable row level security;
revoke all on public.google_place_lookup_budget from public, anon, authenticated;
create function public.reserve_google_place_lookup(p_user_id uuid) returns void
language plpgsql security definer set search_path = '' as $$
begin
 insert into public.google_place_lookup_budget(user_id,lookup_day,lookups)
 values(p_user_id,(now() at time zone 'UTC')::date,1)
 on conflict(user_id,lookup_day) do update set lookups=public.google_place_lookup_budget.lookups+1;
end $$;
create function public.register_verified_google_place(p_place_id text) returns uuid
language plpgsql security definer set search_path = '' as $$
declare result uuid;
begin
 if p_place_id !~ '^[A-Za-z0-9_-]{1,255}$' then raise exception 'invalid place id'; end if;
 insert into public.establishments(google_place_id,name,category_id,category_label,address,neighborhood)
 values(p_place_id,'Local Google Places',null,'Local','','')
 on conflict(google_place_id) do nothing;
 select id into strict result from public.establishments where google_place_id=p_place_id;
 return result;
end $$;
revoke all on function public.reserve_google_place_lookup(uuid) from public,anon,authenticated;
revoke all on function public.register_verified_google_place(text) from public,anon,authenticated;
grant execute on function public.reserve_google_place_lookup(uuid) to service_role;
grant execute on function public.register_verified_google_place(text) to service_role;
commit;
