// Prepared assertions only. The CLI keeps these BLOCKED until a real trusted
// verifier exists. No hash is fabricated and no admin attestation is inserted.
import { check, decodeRows, decodeUuid, UUID } from './guard.mjs';
import { parallel, expectDbError } from './transport.mjs';
function scope(m,fixture) {
  check(fixture && UUID.test(fixture.batchId) && ['A','B'].includes(fixture.user),'REAL_VERIFIED_FIXTURE_REQUIRED');
  const uid=m.users.find(u=>u.label===fixture.user)?.id;
  const photos=m.photos.filter(p=>p.batchId===fixture.batchId && p.userId===uid);
  check(photos.length===fixture.photoCount && fixture.photoCount>0,'VERIFIED_FIXTURE_OUTSIDE_MANIFEST');
}
const one=async(api,table,user)=>{const r=decodeRows(await api.rows(table,'',user));check(r.length===1);return r[0];};
export async function finalizeVerifiedBatch(api,m,fixture) {
  scope(m,fixture);
  const before=await one(api,'my_statistics',fixture.user);
  check(decodeUuid(await api.rpc('finalize_photo_batch',{p_id:fixture.batchId},fixture.user))===fixture.batchId,'VERIFIED_BATCH_RESULT');
  const after=await one(api,'my_statistics',fixture.user);
  check(after.total_points-before.total_points===10*fixture.photoCount,'VERIFIED_PHOTO_REWARD');
  check(after.total_photos-before.total_photos===fixture.photoCount,'VERIFIED_PHOTO_COUNT');
}
export async function finalizeSameVerifiedBatch(api,m,fixture) {
  scope(m,fixture);
  const before=await one(api,'my_statistics',fixture.user);
  const rs=await parallel(6,()=>api.rpc('finalize_photo_batch',{p_id:fixture.batchId},fixture.user));
  check(rs.every(r=>decodeUuid(r)===fixture.batchId),'VERIFIED_BATCH_RETRY');
  const after=await one(api,'my_statistics',fixture.user);
  check(after.total_points-before.total_points===10*fixture.photoCount,'VERIFIED_PHOTO_DUPLICATE_POINTS');
  check(after.total_photos-before.total_photos===fixture.photoCount,'VERIFIED_PHOTO_DUPLICATE_COUNT');
  const history=decodeRows(await api.rows('my_history',`photo_batch_id=eq.${fixture.batchId}`,fixture.user));
  check(history.length===1 && history[0].points===10*fixture.photoCount,'VERIFIED_PHOTO_DUPLICATE_HISTORY');
}
export async function raceVerifiedSameContent(api,m,pair) {
  check(Array.isArray(pair) && pair.length===2,'REAL_VERIFIED_PAIR_REQUIRED');
  pair.forEach(f=>scope(m,f));
  check(pair[0].user!==pair[1].user && pair.every(f=>f.photoCount===1),'SAME_CONTENT_PAIR_SCOPE');
  const before=await Promise.all(pair.map(f=>one(api,'my_statistics',f.user)));
  const rs=await parallel(2,i=>api.rpc('finalize_photo_batch',{p_id:pair[i].batchId},pair[i].user));
  check(rs.filter(r=>r.ok).length===1,'SAME_CONTENT_DOUBLE_WIN');
  const loser=rs.find(r=>!r.ok);expectDbError(loser,[400],'P0001');
  check(loser.data.message==='Conteúdo fotográfico já remunerado','NOT_A_PROVEN_CONTENT_COLLISION');
  const after=await Promise.all(pair.map(f=>one(api,'my_statistics',f.user)));
  check(after.reduce((s,a,i)=>s+a.total_points-before[i].total_points,0)===10,'SAME_CONTENT_DOUBLE_REWARD');
  for(let i=0;i<2;i++) {
    const history=decodeRows(await api.rows('my_history',`photo_batch_id=eq.${pair[i].batchId}`,pair[i].user));
    check(history.length===(rs[i].ok?1:0),'COLLISION_PARTIAL_HISTORY');
  }
}
