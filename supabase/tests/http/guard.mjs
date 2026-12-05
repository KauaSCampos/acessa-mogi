import { randomUUID } from 'node:crypto';

export class CheckFailure extends Error {
  constructor(code) { super(code); this.code = code; }
}
export function check(value, code = 'ASSERTION_FAILED') {
  if (!value) throw new CheckFailure(code);
}
export const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;
export const REF = /^[a-z0-9]{20}$/;
export const CRITERIA = ['ramp','wide-entrance','tactile-floor','accessible-parking','no-stairs',
  'elevator','accessible-bathroom','braille','libras','visual-alert','audio-description','induction-loop'];
export const PHOTO_CATEGORIES = ['Entrada / Rampa','Elevador','Banheiro','Estacionamento','Piso Tátil','Corredor','Sinalização','Outro'];

export function validateTarget(config, requireSecrets = true) {
  check(REF.test(config.testRef ?? '') && REF.test(config.primaryRef ?? ''), 'PROJECT_REFS_REQUIRED');
  check(config.testRef !== config.primaryRef, 'PRIMARY_PROJECT_BLOCKED');
  check(config.ack === `SOMENTE TESTE ${config.testRef}`, 'DISPOSABLE_ACK_REQUIRED');
  check(config.allowRemote === true, 'REMOTE_NOT_AUTHORIZED');
  const origin = `https://${config.testRef}.supabase.co`;
  check(!config.baseUrl || config.baseUrl === origin, 'ENDPOINT_OVERRIDE_BLOCKED');
  if (requireSecrets) {
    for (const [key, role] of [[config.publicKey,'anon'],[config.adminKey,'service_role']]) {
      check(typeof key === 'string' && key.length > 20 && !/[\r\n]/.test(key), 'API_KEY_REQUIRED');
      if (key.startsWith('eyJ')) {
        let payload;
        try { payload = JSON.parse(Buffer.from(key.split('.')[1], 'base64url')); } catch { throw new CheckFailure('INVALID_KEY_SHAPE'); }
        // This is an extra local guard, NOT cryptographic JWT verification.
        check(payload.ref === config.testRef && payload.role === role, 'LEGACY_KEY_PROJECT_OR_ROLE_MISMATCH');
      } else {
        check(key.startsWith(role === 'anon' ? 'sb_publishable_' : 'sb_secret_'), 'API_KEY_TYPE_MISMATCH');
      }
    }
  }
  check(process.env.NODE_TLS_REJECT_UNAUTHORIZED !== '0', 'INSECURE_TLS_BLOCKED');
  return origin;
}

export function safeUrl(origin, path) {
  check(typeof path === 'string' && path.startsWith('/') && !path.startsWith('//'), 'ABSOLUTE_URL_BLOCKED');
  const url = new URL(path, origin);
  check(url.origin === origin && !url.username && !url.password, 'CROSS_PROJECT_REQUEST_BLOCKED');
  check(['/auth/v1/','/rest/v1/','/storage/v1/'].some(p => url.pathname.startsWith(p)), 'UNKNOWN_API_PATH');
  return url;
}

export function createManifest(config) {
  const runId = randomUUID();
  const m = {
    schemaVersion: 1, kind: 'acessa-mogi-http-fixtures', runId,
    testRef: config.testRef, primaryRef: config.primaryRef, createdAt: new Date().toISOString(),
    users: ['A','B'].map(label => ({ label, id: randomUUID(), email: `am-http-${runId}-${label.toLowerCase()}@example.invalid` })),
    places: Array.from({length: 51}, (_, index) => ({id:randomUUID(), index})),
    photos: [], cleanup: { http: 'NOT_STARTED', sql: 'PENDING' }
  };
  return m;
}

export function validateManifest(m, config) {
  validateTarget(config, false);
  check(m?.schemaVersion === 1 && m.kind === 'acessa-mogi-http-fixtures' && UUID.test(m.runId), 'INVALID_MANIFEST');
  const allowed=['schemaVersion','kind','runId','testRef','primaryRef','createdAt','users','places','photos','cleanup','outcomeUnknown'];
  check(Object.keys(m).every(k=>allowed.includes(k)),'UNKNOWN_MANIFEST_FIELD');
  check(m.testRef === config.testRef && m.primaryRef === config.primaryRef, 'MANIFEST_PROJECT_MISMATCH');
  check(Array.isArray(m.users) && m.users.length === 2 && Array.isArray(m.places) && m.places.length === 51, 'INVALID_FIXTURE_SCOPE');
  check(new Set(m.users.map(u=>u.label)).size===2 && new Set(m.places.map(p=>p.index)).size===51
    && m.places.every(p=>Number.isInteger(p.index) && p.index>=0 && p.index<51),'INVALID_FIXTURE_SCOPE');
  const ids = [...m.users.map(u=>u.id), ...m.places.map(p=>p.id)];
  check(ids.every(id=>UUID.test(id)) && new Set(ids).size === ids.length, 'INVALID_FIXTURE_IDS');
  for (const u of m.users) check(Object.keys(u).every(k=>['label','id','email'].includes(k)) && ['A','B'].includes(u.label)
    && u.email === `am-http-${m.runId}-${u.label.toLowerCase()}@example.invalid`, 'INVALID_FIXTURE_EMAIL');
  check(Array.isArray(m.photos) && m.photos.length <= 20, 'INVALID_PHOTO_SCOPE');
  for (const p of m.photos) {
    check(Object.keys(p).every(k=>['id','path','userId','batchId','category','storageWasAbsent'].includes(k)), 'UNKNOWN_PHOTO_MANIFEST_FIELD');
    check(UUID.test(p.id) && UUID.test(p.batchId) && p.path === p.id && m.users.some(u=>u.id === p.userId), 'INVALID_PHOTO_SCOPE');
    check(p.storageWasAbsent===undefined || typeof p.storageWasAbsent==='boolean','INVALID_PHOTO_LINEAGE');
  }
  return m;
}

// Generated only as an artifact. Execution is a separate, explicit psql action.
// No migrations, no schema changes, no DELETE of Storage metadata or digests.
export function cleanupSql(m) {
  validateManifest(m, {testRef:m.testRef,primaryRef:m.primaryRef,ack:`SOMENTE TESTE ${m.testRef}`,allowRemote:true});
  const users = m.users.map(u=>`'${u.id}'::uuid`).join(',');
  // Storage owner_id is text; application/Auth foreign keys remain UUIDs.
  const storageOwners = m.users.map(u=>`'${u.id}'::text`).join(',');
  const places = m.places.map(p=>`'${p.id}'::uuid`).join(',');
  return `-- DESCARTAVEL ${m.testRef}; run ${m.runId}. Somente via cleanup-http-sql.ps1.
begin;
do $$ begin
 if current_user<>'postgres' then raise exception 'Cleanup exige postgres'; end if;
 if exists(select 1 from auth.users where id in (${users})) then
  raise exception 'Cleanup HTTP de usuarios ainda pendente; nao apagar locais';
 end if;
 if exists(select 1 from public.establishments where id in (${places})
  and description is distinct from 'acessa-http-run:${m.runId}') then
  raise exception 'Marcador de propriedade divergente; interrompido';
 end if;
end $$;
delete from public.establishments where id in (${places}) and description='acessa-http-run:${m.runId}';
do $$ begin
 if exists(select 1 from public.establishments where id in (${places})) then
  raise exception 'Restaram locais da execucao';
 end if;
 if exists(select 1 from public.profiles where id in (${users}))
  or exists(select 1 from public.assessments where user_id in (${users}))
  or exists(select 1 from public.community_reviews where user_id in (${users}))
  or exists(select 1 from public.establishment_photos where user_id in (${users}))
  or exists(select 1 from public.photo_batches where user_id in (${users}))
  or exists(select 1 from public.contributions where user_id in (${users}))
  or exists(select 1 from public.point_transactions where user_id in (${users}))
  or exists(select 1 from public.user_achievements where user_id in (${users}))
  or exists(select 1 from storage.objects where bucket_id='establishment-photos' and owner_id in (${storageOwners})) then
  raise exception 'Restaram fontes/objetos de teste';
 end if;
end $$;
commit;
select 'HTTP_FIXTURE_CLEANUP_CONFIRMED' as status;
`;
}

export function decodeRows(response) {
  check(response.ok && Array.isArray(response.data), 'EXPECTED_JSON_ARRAY');
  return response.data;
}
export function decodeUuid(response) {
  check(response.ok && typeof response.data === 'string' && UUID.test(response.data), 'EXPECTED_UUID_SCALAR');
  return response.data;
}
export function safeError(error) {
  return error instanceof CheckFailure ? error.code : 'UNEXPECTED_LOCAL_FAILURE';
}
