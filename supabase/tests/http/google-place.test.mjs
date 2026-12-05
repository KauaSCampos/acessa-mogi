import { test } from 'node:test';
import assert from 'node:assert/strict';
import { createHandler } from '../../functions/google-place/handler.ts';
const config={url:'https://fixture.invalid',serviceKey:'server-fixture',googleKey:'google-fixture'};
const request=(body={place_id:'fixture_place'},auth=true)=>new Request('https://fixture.invalid',{method:'POST',headers:auth ? {Authorization:'Bearer user-fixture'} : {},body:JSON.stringify(body)});
const response=(data,status=200)=>new Response(JSON.stringify(data),{status});
function fixture(overrides={}) {
  const calls=[];
  const handler=createHandler(config,async(url,options)=>{
    calls.push({url,options});
    if(url.endsWith('/auth/v1/user')) return response({id:'verified-user'},overrides.auth ?? 200);
    if(url.endsWith('/reserve_google_place_lookup')) return response(null,overrides.budget ?? 200);
    if(url.startsWith('https://places.googleapis.com/')) return response({id:overrides.id ?? 'fixture_place'},overrides.google ?? 200);
    return response('internal-uuid',overrides.register ?? 200);
  });
  return {handler,calls};
}
test('requires user token before any remote call',async()=>{
  const f=fixture();assert.equal((await f.handler(request({},false))).status,401);assert.equal(f.calls.length,0);
});
test('rejects invalid sessions before Google',async()=>{
  const f=fixture({auth:401});assert.equal((await f.handler(request())).status,401);assert.equal(f.calls.length,1);
});
test('rejects malformed place IDs',async()=>{
  const f=fixture();assert.equal((await f.handler(request({place_id:'../attack'}))).status,400);assert.equal(f.calls.length,1);
});
test('reserves quota before Google and uses verified user',async()=>{
  const f=fixture({budget:400});assert.equal((await f.handler(request({place_id:'fixture_place',user_id:'forged'}))).status,429);
  assert.equal(f.calls.length,2);assert.equal(JSON.parse(f.calls[1].options.body).p_user_id,'verified-user');
});
test('validates ID with ID-only mask and registers only that ID',async()=>{
  const f=fixture();const r=await f.handler(request());assert.equal(r.status,200);assert.deepEqual(await r.json(),{id:'internal-uuid'});
  assert.equal(f.calls[2].options.headers['X-Goog-FieldMask'],'id');assert.deepEqual(JSON.parse(f.calls[3].options.body),{p_place_id:'fixture_place'});
});
test('does not register missing places',async()=>{
  const f=fixture({google:404});assert.equal((await f.handler(request())).status,404);assert.equal(f.calls.length,3);
});
test('does not silently merge replaced IDs',async()=>{
  const f=fixture({id:'replacement'});assert.equal((await f.handler(request())).status,409);assert.equal(f.calls.length,3);
});
test('propagates Google quota without creating place',async()=>{
  const f=fixture({google:429});assert.equal((await f.handler(request())).status,429);assert.equal(f.calls.length,3);
});
test('reports network failure without secrets',async()=>{
  const h=createHandler(config,async()=>{throw new Error('server-fixture')});const r=await h(request());assert.equal(r.status,502);assert.ok(!(await r.text()).includes('server-fixture'));
});
test('missing server configuration does not issue requests',async()=>{
  const h=createHandler({...config,googleKey:''},async()=>{throw new Error('must not call')});assert.equal((await h(request())).status,503);
});
