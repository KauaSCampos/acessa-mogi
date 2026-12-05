// LOCAL UNIT TESTS ONLY. No fetch, sockets, Auth, Storage or remote integration.
import test from 'node:test';
import assert from 'node:assert/strict';
import { inflateSync } from 'node:zlib';
import { validateTarget, safeUrl, createManifest, validateManifest, cleanupSql, decodeRows, decodeUuid, safeError, CheckFailure } from './guard.mjs';
import { imagePng, crc32 } from './png.mjs';
import { plan } from './suite.mjs';
import { storageMissing } from './cleanup.mjs';
import { expectInvalidTokenRejected } from './transport.mjs';

for (const status of [401,403]) {
  test(`OFFLINE: malformed bearer rejection accepts ${status} with bad_jwt`,()=>{
    let diagnostic;
    expectInvalidTokenRejected({ok:false,status,data:{error_code:'bad_jwt'}}, d=>{diagnostic=d;});
    assert.deepEqual(diagnostic,{status,errorCode:'bad_jwt'});
  });
}
test('OFFLINE: missing, unrelated and numeric Auth errors cannot pass',()=>{
  for(const status of [401,403]) for(const data of [{},{code:status},{error_code:'user_banned'},
    {error_code:'not_authenticated'},{error_code:'no_authorization'}]) {
    assert.throws(()=>expectInvalidTokenRejected({ok:false,status,data}),/INVALID_JWT_UNEXPECTED_REJECTION/);
  }
});
test('OFFLINE: successful invalid-token responses are security failures',()=>{
  for(const status of [200,201,204]) {
    assert.throws(()=>expectInvalidTokenRejected({ok:true,status,data:{}}),/INVALID_JWT_SECURITY_FAILURE/);
  }
});
test('OFFLINE: a user identity in an error response is a security failure',()=>{
  for(const identity of [{id:'synthetic-user-id'},{user:{id:'synthetic-user-id'}}]) {
    assert.throws(()=>expectInvalidTokenRejected({ok:false,status:403,data:{error_code:'bad_jwt',...identity}}),
      /INVALID_JWT_SECURITY_FAILURE/);
  }
});
test('OFFLINE: rate limits and server errors are operational impediments',()=>{
  for(const status of [429,500,502,503,599]) {
    assert.throws(()=>expectInvalidTokenRejected({ok:false,status,data:{error_code:'bad_jwt'}}),
      /INVALID_JWT_OPERATIONAL_BLOCKED/);
  }
});
test('OFFLINE: unexpected status never counts as authentication rejection',()=>{
  for(const status of [400,404,302]) {
    assert.throws(()=>expectInvalidTokenRejected({ok:false,status,data:{error_code:'bad_jwt'}}),
      /INVALID_JWT_UNEXPECTED_REJECTION/);
  }
});
test('OFFLINE: diagnostics retain only status and allowlisted code even on failure',()=>{
  const secret='synthetic-private-value';let diagnostic;
  assert.throws(()=>expectInvalidTokenRejected({ok:false,status:403,
    data:{error_code:secret,msg:secret,access_token:secret,user:{id:secret}}},d=>{diagnostic=d;}),
    /INVALID_JWT_SECURITY_FAILURE/);
  assert.deepEqual(diagnostic,{status:403,errorCode:'UNEXPECTED_OR_MISSING'});
  assert.ok(!JSON.stringify(diagnostic).includes(secret));
});

const cfg=()=>({testRef:'a'.repeat(20),primaryRef:'b'.repeat(20),allowRemote:true,
  ack:`SOMENTE TESTE ${'a'.repeat(20)}`,publicKey:'sb_publishable_'+'X'.repeat(32),adminKey:'sb_secret_'+'Y'.repeat(32)});
test('OFFLINE: project principal is blocked before networking',()=>{
  const c=cfg();c.primaryRef=c.testRef;assert.throws(()=>validateTarget(c),/PRIMARY_PROJECT_BLOCKED/);
});
test('OFFLINE: no remote authorization or acknowledgment fails closed',()=>{
  assert.throws(()=>validateTarget({...cfg(),allowRemote:false}),/REMOTE_NOT_AUTHORIZED/);
  assert.throws(()=>validateTarget({...cfg(),ack:''}),/DISPOSABLE_ACK_REQUIRED/);
});
test('OFFLINE: arbitrary URL and credential role overrides are blocked',()=>{
  assert.throws(()=>validateTarget({...cfg(),baseUrl:'https://example.com'}),/ENDPOINT_OVERRIDE_BLOCKED/);
  assert.throws(()=>validateTarget({...cfg(),publicKey:cfg().adminKey}),/API_KEY_TYPE_MISMATCH/);
});
test('OFFLINE: legacy JWT project guard is not a cryptographic claim',()=>{
  const token='eyJhbGciOiJIUzI1NiJ9.'+Buffer.from(JSON.stringify({ref:'c'.repeat(20),role:'service_role'})).toString('base64url')+'.not-a-signature';
  assert.throws(()=>validateTarget({...cfg(),adminKey:token}),/LEGACY_KEY_PROJECT_OR_ROLE_MISMATCH/);
});
test('OFFLINE: same-origin API requests only; no redirect capability',()=>{
  const origin=validateTarget(cfg());
  assert.equal(safeUrl(origin,'/rest/v1/establishments').origin,origin);
  for(const p of ['//other.supabase.co/rest/v1/a','https://example.com','/../bad','/admin']) assert.throws(()=>safeUrl(origin,p));
});
test('OFFLINE: manifest contains scope, never credentials',()=>{
  const m=createManifest(cfg());validateManifest(m,cfg());
  assert.equal(m.places.length,51);assert.equal(m.users.length,2);
  const text=JSON.stringify(m);for(const secret of [cfg().publicKey,cfg().adminKey,'access_token','refresh_token','password']) assert.ok(!text.includes(secret));
});
test('OFFLINE: altered manifest and cross-project cleanup fail closed',()=>{
  const m=createManifest(cfg());
  assert.throws(()=>validateManifest({...m,testRef:'c'.repeat(20)},cfg()),/MANIFEST_PROJECT_MISMATCH/);
  assert.throws(()=>validateManifest({...m,password:'synthetic-not-a-real-secret'},cfg()),/UNKNOWN_MANIFEST_FIELD/);
  m.photos.push({id:'../../x',path:'../../x',userId:m.users[0].id});assert.throws(()=>validateManifest(m,cfg()));
});
test('OFFLINE: cleanup SQL has explicit IDs, marker, and no schema/Storage/ledger deletes',()=>{
  const m=createManifest(cfg());const sql=cleanupSql(m);
  assert.ok(sql.includes(`description='acessa-http-run:${m.runId}'`));
  for(const p of m.places) assert.ok(sql.includes(p.id));
  assert.ok(!/delete from (?:auth\.|storage\.|public\.point_transactions)|drop |truncate |grant |alter /i.test(sql));
  assert.ok(sql.includes('commit;'));assert.ok(sql.includes('HTTP_FIXTURE_CLEANUP_CONFIRMED'));
});
test('OFFLINE: cleanup compares Storage text owners and Auth/application UUIDs without casting owner_id',()=>{
  const m=createManifest(cfg());const sql=cleanupSql(m);
  const users=m.users.map(u=>`'${u.id}'::uuid`).join(',');
  const owners=m.users.map(u=>`'${u.id}'::text`).join(',');
  assert.ok(sql.includes(`from storage.objects where bucket_id='establishment-photos' and owner_id in (${owners})`));
  assert.ok(!sql.includes(`owner_id in (${users})`));
  assert.ok(!/owner_id\s*::\s*uuid/i.test(sql));
  for(const [table,column] of [['auth.users','id'],['public.profiles','id'],
    ...['assessments','community_reviews','establishment_photos','photo_batches','contributions',
      'point_transactions','user_achievements'].map(t=>[`public.${t}`,'user_id'])]) {
    assert.ok(sql.includes(`from ${table} where ${column} in (${users})`),table);
  }
  assert.ok(sql.includes(`id in (${m.places.map(p=>`'${p.id}'::uuid`).join(',')})`));
});

test('OFFLINE: synthetic JSON decoders distinguish scalar and arrays',()=>{
  const m=createManifest(cfg());assert.equal(decodeUuid({ok:true,data:m.runId}),m.runId);
  assert.throws(()=>decodeUuid({ok:true,data:[m.runId]}),/EXPECTED_UUID_SCALAR/);
  assert.deepEqual(decodeRows({ok:true,data:[]}),[]);
  assert.throws(()=>decodeRows({ok:true,data:{}}),/EXPECTED_JSON_ARRAY/);
});
test('OFFLINE: PNG fixture has valid chunks, CRCs and inflated RGBA scanlines',()=>{
  const png=imagePng();assert.equal(png.subarray(0,8).toString('hex'),'89504e470d0a1a0a');
  let cursor=8;const types=[];
  while(cursor<png.length) {
    const length=png.readUInt32BE(cursor);const type=png.subarray(cursor+4,cursor+8).toString();types.push(type);
    assert.equal(crc32(png.subarray(cursor+4,cursor+8+length)),png.readUInt32BE(cursor+8+length));
    if(type==='IDAT') assert.equal(inflateSync(png.subarray(cursor+8,cursor+8+length)).length,8*33);
    cursor+=length+12;
  }
  assert.deepEqual(types,['IHDR','IDAT','IEND']);assert.equal(cursor,png.length);
  assert.ok(!png.equals(imagePng()));
});
test('OFFLINE: plan never claims HTTP execution or a blocked test pass',()=>{
  const p=plan();assert.equal(p.httpExecuted,0);assert.equal(p.httpPassed,0);
  assert.ok(p.cases.length>20);assert.equal(p.cases.filter(c=>c.status==='BLOCKED').length,4);
  assert.ok(p.cases.every(c=>['PREPARED','BLOCKED'].includes(c.status)));
});
test('OFFLINE: raw exceptions and response bodies are not report output',()=>{
  assert.equal(safeError(new Error('private credential text')),'UNEXPECTED_LOCAL_FAILURE');
  assert.equal(safeError(new CheckFailure('SAFE_FIXED_CODE')),'SAFE_FIXED_CODE');
  assert.ok(storageMissing({ok:false,status:404,data:{code:'NoSuchKey'}}));
  assert.ok(!storageMissing({ok:false,status:404,data:{}}));assert.ok(!storageMissing({ok:false,status:403,data:{}}));
});
