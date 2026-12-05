import { randomBytes, randomUUID } from 'node:crypto';
import { check, CheckFailure, CRITERIA, PHOTO_CATEGORIES, decodeRows, decodeUuid } from './guard.mjs';
import { expectOk, expectDbError, expectInvalidTokenRejected, parallel } from './transport.mjs';
import { imagePng } from './png.mjs';
import { storageMissing } from './cleanup.mjs';
import { finalizeVerifiedBatch, finalizeSameVerifiedBatch, raceVerifiedSameContent } from './verified-photo-scenarios.mjs';

const Q = 'Prefer';
const repr = {[Q]:'return=representation'};
const bucket = 'establishment-photos';
const row = r => { const rows=decodeRows(r);check(rows.length===1,'EXPECTED_ONE_ROW');return rows[0]; };
const own = (c,label='A')=>c.m.users.find(u=>u.label===label);
const place = (c,i=0)=>c.m.places[i].id;
const rpcBody = (c,id,selected=[],note='private HTTP note',i=0)=>({p_id:id,p_establishment_id:place(c,i),p_selected:selected,p_note:note});
const stats = async(c,label='A')=>row(await c.api.rows('my_statistics','',label));
const scoreRows = async(c,id)=>decodeRows(await c.api.rows('assessment_answers',`assessment_id=eq.${id}`));
const getAssessment = async(c,id)=>row(await c.api.rows('assessments',`id=eq.${id}`));
const success = r=>r.ok;
const same = (a,b,code)=>check(JSON.stringify(a)===JSON.stringify(b),code);
function addPhoto(c,user,batchId,category='Outro') {
  const id=randomUUID();const p={id,path:id,userId:own(c,user).id,batchId,category};
  c.m.photos.push(p);c.save();return p;
}
async function prepare(c,user,photos,batchId,i=0) {
  const r=await c.api.rpc('prepare_photo_batch',{p_id:batchId,p_establishment_id:place(c,i),
    p_photos:photos.map(p=>({id:p.id,category:p.category,caption:''}))},user);
  check(decodeUuid(r)===batchId,'BATCH_ID_MISMATCH');
}
async function upload(c,p,as,mime='image/png',body=imagePng(),upsert=false) {
  if (p.storageWasAbsent===undefined) {
    const prior=await c.api.request(`/storage/v1/object/info/${bucket}/${p.path}`,{as:'admin'});
    p.storageWasAbsent=storageMissing(prior);c.save();
    check(p.storageWasAbsent,'UPLOAD_PATH_NOT_PROVEN_ABSENT');
  }
  return c.api.request(`/storage/v1/object/${bucket}/${p.path}`,{method:'POST',as,rawBody:true,body,
    headers:{'Content-Type':mime,'x-upsert':String(upsert)}});
}
async function download(c,p,as='A') {
  return c.api.request(`/storage/v1/object/authenticated/${bucket}/${p.path}`,{as,bytes:true});
}

// Only actual HTTP responses can satisfy these cases. No fetch stubs in this runner.
export const cases = [
  ['auth.admin_fixture_and_real_login',async c=>{
    for (const u of c.m.users) {
      // IDs, emails and scope are journaled BEFORE the possibly-committing request.
      const password=`Aa1!${randomBytes(32).toString('base64url')}`;
      const r=await c.api.request('/auth/v1/admin/users',{as:'admin',method:'POST',body:{id:u.id,email:u.email,
        password,email_confirm:true,app_metadata:{acessa_http_run:c.m.runId}}});
      expectOk(r);check(r.data.id===u.id && r.data.app_metadata?.acessa_http_run===c.m.runId,'AUTH_CREATE_SHAPE');
      const login=await c.api.request('/auth/v1/token?grant_type=password',{method:'POST',body:{email:u.email,password}});
      expectOk(login);check(login.data.user?.id===u.id && typeof login.data.access_token==='string'
        && typeof login.data.refresh_token==='string','AUTH_SESSION_SHAPE');
      c.api.sessions.set(u.label,login.data); // tokens/password never persisted
    }
  }],
  ['auth.get_user_refresh_and_invalid_token',async c=>{
    const user=expectOk(await c.api.request('/auth/v1/user',{as:'A'}));check(user.data.id===own(c).id,'AUTH_USER_MISMATCH');
    const refresh=expectOk(await c.api.request('/auth/v1/token?grant_type=refresh_token',{method:'POST',
      body:{refresh_token:c.api.sessions.get('A').refresh_token}}));
    check(refresh.data.user?.id===own(c).id && typeof refresh.data.access_token==='string','REFRESH_SHAPE');
    c.api.sessions.set('A',refresh.data);
    const invalid=await c.api.request('/auth/v1/user',{headers:{Authorization:'Bearer invalid-http-test-token'}});
    expectInvalidTokenRejected(invalid, diagnostic => { c.caseDiagnostics = {invalidToken:diagnostic}; });
  }],
  ['profiles.trigger_privacy_and_zero_statistics',async c=>{
    check(row(await c.api.rows('profiles')).id===own(c).id,'PROFILE_TRIGGER_OR_ISOLATION');
    check(row(await c.api.rows('profiles','','B')).id===own(c,'B').id,'PROFILE_B_ISOLATION');
    expectDbError(await c.api.rows('profiles','','anon'),[401,403],'42501');
    const s=await stats(c);check(s.total_points===0 && s.total_assessments===0 && s.assessment_accuracy_percent===0
      && s.level_id===null,'ZERO_PROFILE_JSON');
    expectOk(await c.api.request(`/rest/v1/profiles?id=eq.${own(c).id}`,{method:'PATCH',as:'A',headers:repr,
      body:{name:'Private name HTTP',initials:'PH',username:`@http.${c.m.runId.slice(0,8)}`}}));
    expectOk(await c.api.request('/rest/v1/user_accessibility_needs',{method:'POST',as:'A',body:{user_id:own(c).id,need_id:'motor'}}));
    check(decodeRows(await c.api.rows('user_accessibility_needs','','B')).length===0,'NEED_LEAK');
  }],
  ['catalogs.exact_twelve_criteria_and_photo_categories',async c=>{
    const cr=decodeRows(await c.api.rows('accessibility_criteria','order=position','anon'));
    same(cr.map(x=>x.id),CRITERIA,'CRITERIA_CONTRACT');
    same(decodeRows(await c.api.rows('photo_categories','order=position','anon')).map(x=>x.id),PHOTO_CATEGORIES,'PHOTO_CATEGORY_CONTRACT');
    check(decodeRows(await c.api.rows('levels','','anon')).length===0,'UNDEFINED_LEVELS_MUST_BE_EMPTY');
    const achievements=decodeRows(await c.api.rows('achievements','','anon'));
    for(const id of ['b1','b2','b3']) check(achievements.find(a=>a.id===id)?.assessment_threshold===null,'INVENTED_BADGE_THRESHOLD');
    check(achievements.find(a=>a.id==='gold')?.assessment_threshold===50,'GOLD_THRESHOLD');
  }],
  ['administration.import_only_scoped_places',async c=>{
    const records=c.m.places.map(p=>({id:p.id,name:`HTTP ${c.m.runId} ${p.index}`,category_id:'food',category_label:'Alimentação',
      address:'HTTP fixture',neighborhood:'HTTP fixture',description:`acessa-http-run:${c.m.runId}`}));
    const r=expectOk(await c.api.request('/rest/v1/establishments',{method:'POST',as:'admin',headers:repr,body:records}));
    check(decodeRows(r).length===51,'IMPORT_COUNT');
    check(row(await c.api.rows('establishments',`id=eq.${place(c)}`,'anon')).id===place(c),'PUBLIC_PLACE_READ');
    expectOk(await c.api.request('/rest/v1/establishment_features',{method:'POST',as:'admin',
      body:{establishment_id:place(c),criterion_id:'ramp',present:false}}));
    const feature=row(await c.api.rows('establishment_features',`establishment_id=eq.${place(c)}`,'anon'));
    check(feature.criterion_id==='ramp' && feature.present===false,'FEATURE_RELATION_JSON');
    expectDbError(await c.api.request('/rest/v1/establishments',{method:'POST',as:'A',body:records[0]}),[403],'42501');
  }],
  ['assessment.zero_percent_is_valid_and_pays_fifty',async c=>{
    c.assessmentId=randomUUID();
    check(decodeUuid(await c.api.rpc('submit_assessment',rpcBody(c,c.assessmentId)))===c.assessmentId,'ASSESSMENT_UUID_SCALAR');
    const a=await getAssessment(c,c.assessmentId);const answers=await scoreRows(c,c.assessmentId);
    check(a.score===0 && a.revision===1 && answers.length===12 && answers.every(x=>x.present===false),'ZERO_ASSESSMENT');
    const s=await stats(c);check(s.total_points===50 && s.total_assessments===1 && s.total_contributions===1,'FIRST_REWARD');
  }],
  ['assessment.concurrent_same_id_same_payload',async c=>{
    const responses=await parallel(6,()=>c.api.rpc('submit_assessment',rpcBody(c,c.assessmentId)));
    check(responses.every(r=>decodeUuid(r)===c.assessmentId),'IDEMPOTENT_CONCURRENT_SUBMIT');
    const s=await stats(c);check(s.total_points===50 && s.total_contributions===1,'DUPLICATE_REWARD');
  }],
  ['assessment.concurrent_same_id_divergent_payload',async c=>{
    const id=randomUUID();
    const rs=await parallel(2,i=>c.api.rpc('submit_assessment',rpcBody(c,id,i?['ramp']:[],`divergent-${i}`,1)));
    check(rs.filter(success).length===1,'DIVERGENT_SUBMIT_WINNERS');
    for(const r of rs.filter(r=>!r.ok)) expectDbError(r,[400],'P0001');
    check((await stats(c)).total_points===100,'DIVERGENT_SUBMIT_REWARD');
  }],
  ['assessment.concurrent_different_ids_same_user_place',async c=>{
    const rs=await parallel(6,()=>c.api.rpc('submit_assessment',rpcBody(c,randomUUID(),['ramp'],'different-ids',2)));
    check(rs.filter(success).length===1,'SAME_PLACE_WINNERS');
    for(const r of rs.filter(r=>!r.ok)) expectDbError(r,[409],'23505');
    const s=await stats(c);check(s.total_points===150 && s.total_assessments===3,'SAME_PLACE_REWARD');
  }],
  ['assessment.concurrent_revision_conflict_and_retry',async c=>{
    const inputs=[{p_id:c.assessmentId,p_selected:['ramp'],p_note:'edit-one',p_expected_revision:1},
      {p_id:c.assessmentId,p_selected:['ramp','braille'],p_note:'edit-two',p_expected_revision:1}];
    const rs=await parallel(2,i=>c.api.rpc('update_assessment',inputs[i]));
    check(rs.filter(success).length===1 && rs.find(success).data===2,'REVISION_WINNERS');
    expectDbError(rs.find(r=>!r.ok),[400],'P0001');
    const winner=inputs[rs.findIndex(success)];
    const retries=await parallel(4,()=>c.api.rpc('update_assessment',winner));
    check(retries.every(r=>r.ok && r.data===2),'EDIT_RETRY_REVISION');
    check((await stats(c)).total_points===150,'EDIT_REWARD_CHANGED');
  }],
  ['assessment.all_scores_and_twelve_boolean_answers',async c=>{
    let revision=(await getAssessment(c,c.assessmentId)).revision;
    for(let n=0;n<=12;n++) {
      const r=expectOk(await c.api.rpc('update_assessment',{p_id:c.assessmentId,p_selected:CRITERIA.slice(0,n),p_note:`score-${n}`,p_expected_revision:revision}));
      check(Number.isInteger(r.data) && r.data===revision+1,'REVISION_JSON_INTEGER');revision=r.data;
      const a=await getAssessment(c,c.assessmentId); const answers=await scoreRows(c,c.assessmentId);
      check(a.score===Math.round(n*100/12) && a.verified===false && Number.isFinite(Date.parse(a.updated_at)),'SCORE_OR_TIMESTAMP');
      check(answers.length===12 && answers.every(x=>typeof x.present==='boolean') && answers.filter(x=>x.present).length===n,'ANSWER_CONTRACT');
    }
    check((await stats(c)).total_points===150,'SCORE_EDITS_PAID_AGAIN');
  }],
  ['errors.null_unknown_duplicate_criteria_and_pagination',async c=>{
    for(const selected of [null,['invented'],['ramp','ramp'],['ramp',null]]) {
      expectDbError(await c.api.rpc('submit_assessment',rpcBody(c,randomUUID(),selected)),[400],'P0001');
    }
    expectDbError(await c.api.rpc('list_public_assessments',{p_establishment_id:place(c),p_limit:null,p_offset:0},'anon'),[400],'P0001');
    expectDbError(await c.api.rpc('submit_assessment',rpcBody(c,randomUUID()),'anon'),[401,403],'42501');
    const bad=await c.api.rpc('submit_assessment',{p_id:'not-uuid',p_establishment_id:place(c),p_selected:[]});
    expectDbError(bad,[400],'22P02');
  }],
  ['rpc.void_note_edit_and_aggregate_number_decoding',async c=>{
    const r=expectOk(await c.api.rpc('edit_assessment_note',{p_id:c.assessmentId,p_note:'Private note edited over HTTP'}));
    check([200,204].includes(r.status) && r.data===null,'VOID_RPC_RESPONSE_SHAPE');
    const s=await stats(c);
    check(Number.isSafeInteger(s.total_points) && Number.isSafeInteger(s.total_contributions)
      && s.total_points===150 && s.total_photos===0,'STATISTICS_NUMBER_DECODING');
    check((await getAssessment(c,c.assessmentId)).note==='Private note edited over HTTP','NOTE_NOT_SAVED');
  }],
  ['permissions.cross_user_reads_and_writes',async c=>{
    check(decodeRows(await c.api.rows('assessments',`id=eq.${c.assessmentId}`,'B')).length===0,'PRIVATE_ASSESSMENT_LEAK');
    const changed=decodeRows(await c.api.request(`/rest/v1/profiles?id=eq.${own(c).id}`,{method:'PATCH',as:'B',headers:repr,body:{name:'intrusion'}}));
    check(changed.length===0 && row(await c.api.rows('profiles')).name==='Private name HTTP','CROSS_USER_PROFILE_WRITE');
    expectDbError(await c.api.rpc('edit_assessment_note',{p_id:c.assessmentId,p_note:'intrusion'},'B'),[400],'P0001');
    expectDbError(await c.api.request('/rest/v1/user_accessibility_needs',{method:'POST',as:'B',body:{user_id:own(c).id,need_id:'visual'}}),[403],'42501');
  }],
  ['permissions.no_direct_points_badges_or_private_schema',async c=>{
    const point=row(await c.api.rows('point_transactions',`assessment_id=eq.${c.assessmentId}`));
    const copy={...point,id:randomUUID()};delete copy.created_at;
    expectDbError(await c.api.request('/rest/v1/point_transactions',{method:'POST',as:'A',body:copy}),[403],'42501');
    expectDbError(await c.api.request('/rest/v1/point_transactions',{method:'POST',as:'admin',body:copy}),[403],'42501');
    expectDbError(await c.api.request('/rest/v1/user_achievements',{method:'POST',as:'A',body:{user_id:own(c).id,achievement_id:'gold'}}),[403],'42501');
    const privateSchema=await c.api.request('/rest/v1/photo_verifications',{as:'A',headers:{'Accept-Profile':'acessa_private'}});
    expectDbError(privateSchema,[406],'PGRST106');
    const noAttest=await c.api.rpc('attest_photo_content',{p_photo_id:randomUUID(),p_storage_object_id:randomUUID(),
      p_storage_version:'test',p_content_sha256:'a'.repeat(64),p_byte_size:100,p_mime_type:'image/png'});
    expectDbError(noAttest,[403],'42501');
  }],
  ['public.checklist_projection_omits_private_data',async c=>{
    const rows=decodeRows(await c.api.rpc('list_public_assessments',{p_establishment_id:place(c)},'anon'));
    check(rows.length===1 && rows[0].score===100 && Object.keys(rows[0].answers).length===12,'PUBLIC_ASSESSMENT_JSON');
    for(const r of rows) {
      check(!['user_id','note','name','email','username','need_id'].some(k=>k in r),'PUBLIC_IDENTITY_LEAK');
      check(!JSON.stringify(r).includes('Private name HTTP'),'PUBLIC_PROFILE_LEAK');
    }
    const aggregate=row(await c.api.rpc('establishment_assessment_statistics',{p_establishment_id:place(c)},'anon'));
    check(aggregate.total_ratings===1 && aggregate.mean_checklist_score===100,'AGGREGATE_JSON');
  }],
  ['review.public_alias_optional_need_and_no_invented_points',async c=>{
    const input={p_id:randomUUID(),p_establishment_id:place(c),p_comment:'Public HTTP fixture',p_score:90,
      p_public_name:'HTTP alias',p_public_initials:'HA',p_shared_need:null};
    decodeUuid(await c.api.rpc('submit_community_review',input));decodeUuid(await c.api.rpc('submit_community_review',input));
    const r=row(await c.api.rpc('list_public_reviews',{p_establishment_id:place(c)},'B'));
    check(r.public_name==='HTTP alias' && r.shared_need_id===null && !('user_id' in r),'PUBLIC_REVIEW_PRIVACY');
    check((await stats(c)).total_points===150,'WRITTEN_REVIEW_INVENTED_REWARD');
    const history=decodeRows(await c.api.rows('my_history'));
    check(history.filter(x=>x.kind==='review').length===1 && history.find(x=>x.kind==='review').points===0,'REVIEW_HISTORY');
  }],
  ['isolation.same_place_different_user_is_independent',async c=>{
    decodeUuid(await c.api.rpc('submit_assessment',rpcBody(c,randomUUID(),['ramp'],'B assessment'),'B'));
    const s=await stats(c,'B');check(s.total_points===50 && s.total_assessments===1,'B_REWARD_ISOLATION');
    check((await stats(c)).total_points===150,'A_REWARD_ISOLATION');
  }],
  ['storage.reserve_real_files_and_manifest_idempotence',async c=>{
    c.batchId=randomUUID();c.goodPhotos=Array.from({length:3},()=>addPhoto(c,'A',c.batchId));
    await prepare(c,'A',c.goodPhotos,c.batchId);await prepare(c,'A',c.goodPhotos,c.batchId);
    c.pngs=new Map();
    for(const p of c.goodPhotos) {
      const png=imagePng();c.pngs.set(p.id,png);
      expectOk(await upload(c,p,'A','image/png',png));
      const got=await download(c,p);check(got.ok && got.bytes.equals(png),'REAL_UPLOAD_DOWNLOAD_BYTES');
    }
    const saved=decodeRows(await c.api.rows('establishment_photos',`batch_id=eq.${c.batchId}`));
    check(saved.length===3 && saved.every(p=>p.caption==='Outro' && p.category_id==='Outro'),'PHOTO_MANIFEST_OR_CAPTION');
  }],
  ['storage.cross_user_private_and_no_overwrite',async c=>{
    const unreserved=addPhoto(c,'A',randomUUID());
    check(storageMissing(await c.api.request(`/storage/v1/object/info/${bucket}/${unreserved.path}`,{as:'admin'})),
      'UNRESERVED_TEST_PATH_NOT_PROVEN_ABSENT');
    check(!(await upload(c,unreserved,'A')).ok,'UNRESERVED_UPLOAD_ALLOWED');
    const p=c.goodPhotos[0];check(!(await download(c,p,'B')).ok && !(await download(c,p,'anon')).ok,'DRAFT_DOWNLOAD_LEAK');
    const old=c.pngs.get(p.id);
    check(!(await upload(c,p,'A','image/png',imagePng(),true)).ok,'OVERWRITE_ALLOWED');
    const got=await download(c,p);check(got.ok && got.bytes.equals(old),'OVERWRITE_CHANGED_BYTES');
    const batch=randomUUID();const other=addPhoto(c,'B',batch);await prepare(c,'B',[other],batch);
    check(!(await upload(c,other,'A')).ok,'OTHER_OWNER_UPLOAD_ALLOWED');
  }],
  ['storage.mime_size_and_missing_upload_rejected',async c=>{
    const batch=randomUUID();const p=addPhoto(c,'A',batch);const q=addPhoto(c,'A',batch);await prepare(c,'A',[p,q],batch);
    check(!(await upload(c,p,'A','text/plain',Buffer.from('HTTP negative fixture'))).ok,'UNSUPPORTED_MIME_ACCEPTED');
    check(!(await upload(c,q,'A','image/png',Buffer.alloc(10*1024*1024+1))).ok,'BUCKET_SIZE_LIMIT_NOT_ENFORCED');
    const r=await c.api.rpc('finalize_photo_batch',{p_id:batch});expectDbError(r,[400],'P0001');
    check(r.data.message.startsWith('Upload ainda não concluído'),'MISSING_UPLOAD_ERROR');
  }],
  ['storage.no_points_without_real_verifier_even_concurrently',async c=>{
    const rs=await parallel(4,()=>c.api.rpc('finalize_photo_batch',{p_id:c.batchId}));
    for(const r of rs) {expectDbError(r,[400],'P0001');check(r.data.message==='Foto aguardando verificação confiável de conteúdo','VERIFIER_GUARD_MESSAGE');}
    const s=await stats(c);check(s.total_points===150 && s.total_photos===0,'UNVERIFIED_PHOTO_REWARD');
    check(decodeRows(await c.api.rpc('list_public_photos',{p_establishment_id:place(c)},'anon')).length===0,'UNVERIFIED_PUBLICATION');
    check(decodeRows(await c.api.rows('my_history','kind=eq.photo')).length===0,'PARTIAL_PHOTO_HISTORY');
  }],
  ['storage.caption_edit_and_signed_download',async c=>{
    const p=c.goodPhotos[0];expectOk(await c.api.rpc('edit_photo',{p_id:p.id,p_category:'Elevador',p_caption:'HTTP caption',p_hidden:true}));
    const saved=row(await c.api.rows('establishment_photos',`id=eq.${p.id}`));check(saved.hidden===true && saved.caption==='HTTP caption','PHOTO_EDIT');
    expectDbError(await c.api.rpc('edit_photo',{p_id:p.id,p_category:'Outro',p_caption:'intrusion',p_hidden:false},'B'),[400],'P0001');
    const deniedSign=await c.api.request(`/storage/v1/object/sign/${bucket}/${p.path}`,{as:'B',method:'POST',body:{expiresIn:30}});
    check(!deniedSign.ok,'OTHER_USER_SIGNED_URL_ALLOWED');
    const signed=expectOk(await c.api.request(`/storage/v1/object/sign/${bucket}/${p.path}`,{as:'A',method:'POST',body:{expiresIn:30}}));
    check(typeof signed.data.signedURL==='string','SIGNED_URL_SHAPE');
    const relative=signed.data.signedURL;
    check(relative.startsWith('/object/sign/'),'SIGNED_URL_SCOPE');
    const bytes=await c.api.request('/storage/v1'+relative,{bytes:true});
    check(bytes.ok && bytes.bytes.equals(c.pngs.get(p.id)),'SIGNED_DOWNLOAD_BYTES');
    // Never log/persist this URL: its query string contains a bearer capability.
  }],
  ['gamification.gold_at_fifty_and_concurrent_unlock_once',async c=>{
    for(let i=3;i<49;i++) decodeUuid(await c.api.rpc('submit_assessment',rpcBody(c,randomUUID(),[],'gold fixture',i)));
    let s=await stats(c);check(s.total_assessments===49 && s.total_points===2450,'FORTY_NINE_STATS');
    check(decodeRows(await c.api.rows('user_achievements')).length===0,'GOLD_UNLOCKED_TOO_EARLY');
    const id=randomUUID();const rs=await parallel(6,()=>c.api.rpc('submit_assessment',rpcBody(c,id,[],'fiftieth',49)));
    check(rs.every(r=>decodeUuid(r)===id),'FIFTIETH_RETRY');
    s=await stats(c);check(s.total_assessments===50 && s.total_contributions===51 && s.total_photos===0
      && s.total_points===2500 && s.level_id===null,'FIFTIETH_STATS');
    const history=decodeRows(await c.api.rows('my_history'));
    check(history.filter(x=>x.kind==='checklist').length===50 && history.reduce((n,x)=>n+x.points,0)===2500,
      'HISTORY_AGGREGATE_MISMATCH');
    const badges=decodeRows(await c.api.rows('user_achievements'));check(badges.length===1 && badges[0].achievement_id==='gold','GOLD_DUPLICATED_OR_INVENTED_BADGES');
    const progress=decodeRows(await c.api.rows('my_achievement_progress')).find(x=>x.id==='gold');
    check(progress.current_assessments===50 && typeof progress.unlocked_at==='string','GOLD_PROGRESS_JSON');
  }],
  ['auth.logout_revokes_refresh_not_immediate_access_jwt',async c=>{
    const refresh=c.api.sessions.get('B').refresh_token;
    expectOk(await c.api.request('/auth/v1/logout?scope=global',{method:'POST',as:'B'}));
    const r=await c.api.request('/auth/v1/token?grant_type=refresh_token',{method:'POST',body:{refresh_token:refresh}});
    check(!r.ok && [400,401,422].includes(r.status),'LOGOUT_REFRESH_NOT_REVOKED');
    // JWT access tokens are stateless and may remain valid until exp; no false
    // assertion that logout makes every old REST token immediately invalid.
  }],
  ['storage.verified_photo_ten_points_each',async c=>finalizeVerifiedBatch(c.api,c.m,c.verifiedBatch),'TRUSTED_IMAGE_VERIFIER_NOT_IMPLEMENTED'],
  ['storage.concurrent_verified_batch_single_reward',async c=>finalizeSameVerifiedBatch(c.api,c.m,c.verifiedBatch),'TRUSTED_IMAGE_VERIFIER_NOT_IMPLEMENTED'],
  ['storage.concurrent_identical_content_across_users',async c=>raceVerifiedSameContent(c.api,c.m,c.verifiedPair),'TRUSTED_IMAGE_VERIFIER_NOT_IMPLEMENTED'],
  ['auth.naturally_expired_signed_jwt',async()=>{throw new CheckFailure('REAL_EXPIRED_JWT_REQUIRED');},'NO_REAL_EXPIRED_JWT_FIXTURE_NO_FORGED_EXPIRATION']
];

export function plan() {
  return {mode:'PLAN_NO_NETWORK',httpExecuted:0,httpPassed:0,cases:cases.map(([id,,blocked])=>({id,status:blocked?'BLOCKED':'PREPARED',reason:blocked??null}))};
}
