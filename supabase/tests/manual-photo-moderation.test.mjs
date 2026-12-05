// Actual embedded PostgreSQL; synthetic Auth/Storage TABLES (no HTTP services/remote calls).
// Dependency is installed under build/sql-check, never in the Android application.
import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { PGlite } from '../../build/sql-check/node_modules/@electric-sql/pglite/dist/index.js';

test('manual photo moderation SQL, RLS and ledger (local PostgreSQL with Auth/Storage schema shims)',async t=>{
 const db=new PGlite();
 const uid='11111111-1111-4111-8111-111111111111',other='22222222-2222-4222-8222-222222222222';
 const place='33333333-3333-4333-8333-333333333333',batch='44444444-4444-4444-8444-444444444444';
 const a='55555555-5555-4555-8555-555555555555',b='66666666-6666-4666-8666-666666666666',c='77777777-7777-4777-8777-777777777777';
 const scalar=async sql=>Object.values((await db.query(sql)).rows[0])[0];
 const actor=async(id=uid)=>db.exec(`reset role;set request.jwt.claim.sub='${id}';set request.jwt.claim.role='authenticated';set role authenticated;`);
 const admin=async()=>db.exec('reset role;reset request.jwt.claim.sub;reset request.jwt.claim.role;');
 try {
  await db.exec(`create role anon;create role authenticated;create role service_role bypassrls;
   create schema auth;create schema storage;
   create table auth.users(id uuid primary key);
   create function auth.uid() returns uuid language sql stable as $$select nullif(current_setting('request.jwt.claim.sub',true),'')::uuid$$;
   create function auth.role() returns text language sql stable as $$select nullif(current_setting('request.jwt.claim.role',true),'')$$;
   grant usage on schema auth,storage to anon,authenticated,service_role;
   create table storage.buckets(id text primary key,name text,public boolean default false,file_size_limit bigint,allowed_mime_types text[]);
   create table storage.objects(id uuid primary key default gen_random_uuid(),bucket_id text,name text,owner_id text,version text default 'v1',metadata jsonb,unique(bucket_id,name));
   alter table storage.objects enable row level security;alter table storage.buckets enable row level security;
   grant select,insert,update,delete on storage.objects,storage.buckets to anon,authenticated,service_role;
   create policy permissive_auth on storage.objects for all to authenticated using(true) with check(true);
   create policy permissive_anon on storage.objects for all to anon using(true) with check(true);`);
  await t.test('all three original migrations execute without SQL errors',async()=>{
   for(const file of ['202611070001_initial_schema.sql','202611140001_google_places_draft.sql','202611170001_manual_photo_moderation.sql'])
    await db.exec(await readFile(new URL('../migrations/'+file,import.meta.url),'utf8'));
  });
  await t.test('migration refuses a public or unbounded bucket before changing schema',async()=>{
   const sql=await readFile(new URL('../migrations/202611170001_manual_photo_moderation.sql',import.meta.url),'utf8');
   for(const bad of ['public=true','file_size_limit=null']) {
    await db.exec(`update storage.buckets set ${bad} where id='establishment-photos';`);
    await assert.rejects(db.exec(sql),/exige PRIVADO, 10 MiB/);
    await db.exec("rollback;update storage.buckets set public=false,file_size_limit=10485760 where id='establishment-photos';");
   }
  });
  await db.exec(`insert into auth.users values('${uid}'),('${other}');
   insert into public.establishments(id,name,category_id,category_label,address,neighborhood) values('${place}','Synthetic place','food','Alimentação','Synthetic street','Synthetic');`);
  await actor();
  await t.test('owner reserves an immutable pending manifest, with no public photo',async()=>{
   await db.query('select public.prepare_photo_batch($1,$2,$3)',[batch,place,[
    {id:a,category:'Entrada / Rampa',caption:'Entrada'}, {id:b,category:'Outro',caption:'Outra'}, {id:c,category:'Outro',caption:'Rejeitar'}]]);
   assert.equal(Number(await scalar(`select count(*) from public.establishment_photos where moderation_status='PENDING'`)),3);
   assert.equal(Number(await scalar(`select count(*) from public.list_public_photos('${place}')`)),0);
  });
  await t.test('missing upload cannot finalize and grants no points',async()=>{
   await assert.rejects(db.query('select public.finalize_photo_batch($1)',[batch]),/Upload ausente/);
   assert.equal(Number(await scalar('select total_points from public.my_statistics')),0);
  });
  await t.test('only the reserved owner may insert the storage object',async()=>{
   await actor(other);
   await assert.rejects(db.query("insert into storage.objects(bucket_id,name,owner_id,metadata) values('establishment-photos',$1,$2,$3)",[a,other,{size:10,mimetype:'image/jpeg'}]),/row-level security/);
   await actor();
   for(const id of [a,b,c]) await db.query("insert into storage.objects(bucket_id,name,owner_id,metadata) values('establishment-photos',$1,$2,$3)",[id,uid,{size:10,mimetype:'image/jpeg'}]);
  });
  await t.test('finalize is idempotent, leaves PENDING and awards zero',async()=>{
   await db.query('select public.finalize_photo_batch($1)',[batch]);await db.query('select public.finalize_photo_batch($1)',[batch]);
   assert.equal(Number(await scalar('select total_points from public.my_statistics')),0);
   assert.equal(Number(await scalar(`select count(*) from public.list_my_photo_statuses('${place}') where moderation_status='PENDING'`)),3);
   assert.equal(Number(await scalar(`select count(*) from public.list_public_photos('${place}')`)),0);
  });
  await t.test('pending object is readable only by owner, even with permissive unrelated policies',async()=>{
   assert.equal(Number(await scalar('select count(*) from storage.objects')),3);
   await actor(other);assert.equal(Number(await scalar('select count(*) from storage.objects')),0);
   assert.equal(Number(await scalar(`select count(*) from public.list_my_photo_statuses('${place}')`)),0);
   await admin();await db.exec('set role anon');assert.equal(Number(await scalar('select count(*) from storage.objects')),0);
   await actor();
  });
  await t.test('app cannot approve, edit moderation columns or call admin queue',async()=>{
   await assert.rejects(db.query("select public.moderate_photo($1,'APPROVED','v1',$2)",[a,'a'.repeat(64)]),/permission denied/);
   await assert.rejects(db.query("update public.establishment_photos set moderation_status='APPROVED' where id=$1",[a]),/permission denied/);
   await assert.rejects(db.query('select * from public.admin_pending_photos'),/permission denied/);
   await assert.rejects(db.query("select public.edit_photo($1,'Outro','modified',false)",[a]),/enviada não pode ser editada/);
  });
  await t.test('submitted bytes cannot be overwritten or deleted by owner',async()=>{
   assert.equal((await db.query("update storage.objects set version='changed' returning id")).rows.length,0);
   assert.equal((await db.query('delete from storage.objects returning id')).rows.length,0);
  });
  await admin();
  await t.test('approval rejects stale object version before publishing',async()=>{
   await assert.rejects(db.query("select public.moderate_photo($1,'APPROVED','old',$2)",[a,'a'.repeat(64)]),/Objeto\/versão inválidos/);
   assert.equal(Number(await scalar('select count(*) from public.point_transactions')),0);
  });
  await t.test('admin approval publishes and credits exactly ten once',async()=>{
   await db.query("select public.moderate_photo($1,'APPROVED','v1',$2)",[a,'a'.repeat(64)]);
   await db.query("select public.moderate_photo($1,'APPROVED','v1',$2)",[a,'a'.repeat(64)]);
   assert.equal(Number(await scalar('select sum(amount) from public.point_transactions')),10);
   assert.equal(Number(await scalar(`select count(*) from public.list_public_photos('${place}')`)),1);
  });
  await t.test('global content digest prevents duplicate rewards',async()=>{
   await assert.rejects(db.query("select public.moderate_photo($1,'APPROVED','v1',$2)",[b,'a'.repeat(64)]),/já remunerado/);
   assert.equal(await scalar(`select moderation_status from public.establishment_photos where id='${b}'`),'PENDING');
  });
  await t.test('entrance cover outranks a more recently approved other image',async()=>{
   await db.query("select public.moderate_photo($1,'APPROVED','v1',$2)",[b,'b'.repeat(64)]);
   assert.equal(await scalar(`select id from public.list_public_photos('${place}',1,0)`),a);
   assert.equal(Number(await scalar('select sum(amount) from public.point_transactions')),20);
   assert.equal(Number(await scalar('select count(*) from public.contributions')),1);
  });
  await t.test('rejection stays private and does not award points',async()=>{
   await db.query("select public.moderate_photo($1,'REJECTED',null,null,'Synthetic review')",[c]);
   assert.equal(Number(await scalar('select sum(amount) from public.point_transactions')),20);
   await actor(other);assert.equal(Number(await scalar('select count(*) from storage.objects')),2);
   await actor();assert.equal(Number(await scalar(`select count(*) from public.list_my_photo_statuses('${place}') where moderation_status='REJECTED'`)),1);
  });
  await t.test('direct publication is transactional and restores only explicitly matched legacy photos',async()=>{
   const older='81000000-0000-4000-8000-000000000001';
   const newer='81000000-0000-4000-8000-000000000002';
   const legacy='82000000-0000-4000-8000-000000000001';
   const fresh='82000000-0000-4000-8000-000000000002';
   const second='82000000-0000-4000-8000-000000000003';
   const reserve=async (batchId, ids)=>db.query('select public.prepare_photo_batch($1,$2,$3)',[batchId,place,
    ids.map(id=>({id,category:'Outro',caption:'Teste'}))]);
   const upload=async id=>db.query("insert into storage.objects(bucket_id,name,owner_id,metadata) values('establishment-photos',$1,$2,$3)",
    [id,uid,{size:10,mimetype:'image/jpeg'}]);
   const finalize=async id=>db.query('select public.finalize_photo_batch($1)',[id]);
   await actor();
   await reserve(older,[legacy]);
   await upload(legacy);
   await finalize(older);
   await admin();
   await db.query('update public.establishments set google_place_id=$1 where id=$2',['verified-fixture',place]);
   await db.exec(await readFile(new URL('../migrations/202611180001_direct_photo_publication.sql',import.meta.url),'utf8'));

   await actor();
   await reserve(newer,[fresh,second]);
   await upload(fresh);
   await assert.rejects(finalize(newer),/Upload ausente/);
   assert.equal(Number(await scalar('select total_points from public.my_statistics')),20);
   assert.equal(Number(await scalar("select count(*) from public.establishment_photos where batch_id='"+newer+"' and published_at is not null")),0);
   await upload(second);
   await actor(other);
   await assert.rejects(finalize(newer),/não autorizado/);
   await actor();
   await finalize(newer);
   await finalize(newer);
   assert.equal(Number(await scalar('select total_points from public.my_statistics')),40);
   assert.equal(Number(await scalar('select total_photos from public.my_statistics')),4);
   assert.equal(Number(await scalar('select count(*) from public.my_history')),2);
   await assert.rejects(db.query('update public.point_transactions set amount=100 where user_id=$1',[uid]),/permission denied/);
   await assert.rejects(db.query('update public.establishment_photos set moderation_status=$1 where id=$2',['APPROVED',legacy]),/permission denied/);
   await assert.rejects(db.query('select public.publish_legacy_photo($1,$2,$3)',[legacy,place,'verified-fixture']),/permission denied/);
   await actor(other);
   assert.equal(Number(await scalar(`select count(*) from storage.objects where name='${fresh}'`)),1);
   assert.equal(Number(await scalar(`select count(*) from storage.objects where name='${legacy}'`)),0);
   await admin();
   assert.equal(await scalar(`select moderation_status from public.establishment_photos where id='${legacy}'`),'PENDING');
   await assert.rejects(db.query('select public.publish_legacy_photo($1,$2,$3)',[legacy,place,'wrong-fixture']),/no rows/);
   for (let attempt=0; attempt<2; attempt++) {
    await db.query('select public.publish_legacy_photo($1,$2,$3)',[legacy,place,'verified-fixture']);
   }
   await actor();
   assert.equal(Number(await scalar('select total_points from public.my_statistics')),50);
   assert.equal(Number(await scalar('select count(*) from public.my_history')),3);
   assert.equal(Number(await scalar(`select count(*) from public.point_transactions where photo_id='${legacy}'`)),1);
  });
 } finally { await db.close(); }
});
