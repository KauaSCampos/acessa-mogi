import { check, validateManifest } from './guard.mjs';
import { expectOk } from './transport.mjs';

export function storageMissing(r) {
  return !r.ok && [400,404].includes(r.status) && (r.data?.code==='NoSuchKey'
    || r.data?.error==='NoSuchKey' || (Number(r.data?.statusCode ?? r.status)===404 && r.data?.error==='not_found'));
}
export async function cleanupHttp(c) {
  validateManifest(c.m,c.config);
  const results=[]; let storageComplete=true;
  const provedUsers=new Set();
  // Verify server-held run ownership BEFORE deleting any bytes, not just before
  // deleting accounts. Manifest IDs alone are not evidence of ownership.
  for(const u of c.m.users) {
    const account=await c.api.request(`/auth/v1/admin/users/${u.id}`,{as:'admin'});
    if (account.status===404) continue;
    expectOk(account);
    check(account.data.id===u.id && account.data.email===u.email
      && account.data.app_metadata?.acessa_http_run===c.m.runId,'CLEANUP_ACCOUNT_SCOPE_UNPROVEN');
    provedUsers.add(u.id);
  }
  // No broad bucket clear, user list purge or query by email prefix.
  for(const p of c.m.photos) {
    try {
      const info=await c.api.request(`/storage/v1/object/info/establishment-photos/${p.path}`,{as:'admin'});
      if (!storageMissing(info)) {
        expectOk(info);
        check(provedUsers.has(p.userId) && p.storageWasAbsent===true,'CLEANUP_OBJECT_LINEAGE_UNPROVEN');
        const domain=expectOk(await c.api.rows('establishment_photos',`id=eq.${p.id}`,'admin'));
        check(Array.isArray(domain.data) && domain.data.length===1 && domain.data[0].user_id===p.userId
          && c.m.places.some(e=>e.id===domain.data[0].establishment_id),'CLEANUP_PHOTO_OWNERSHIP_MISMATCH');
        const establishment=expectOk(await c.api.rows('establishments',`id=eq.${domain.data[0].establishment_id}`,'admin'));
        check(establishment.data.length===1 && establishment.data[0].description===`acessa-http-run:${c.m.runId}`,
          'CLEANUP_PLACE_SCOPE_UNPROVEN');
        // Storage info does not expose owner_id in current API. Prove lineage
        // through absence-before-write + reserved domain row + server run markers.
        const objectOwner=info.data.owner_id ?? info.data.ownerId ?? info.data.owner;
        if (objectOwner!==undefined && objectOwner!==null) check(objectOwner===p.userId,'CLEANUP_STORAGE_OWNER_MISMATCH');
        expectOk(await c.api.request('/storage/v1/object/establishment-photos',{method:'DELETE',as:'admin',body:{prefixes:[p.path]}}));
        check(storageMissing(await c.api.request(`/storage/v1/object/info/establishment-photos/${p.path}`,{as:'admin'})),
          'CLEANUP_OBJECT_STILL_PRESENT');
      }
      results.push({resourceId:p.id,kind:'storage',status:'ABSENCE_CONFIRMED'});
    } catch {
      storageComplete=false;results.push({resourceId:p.id,kind:'storage',status:'MANUAL_RECONCILIATION_REQUIRED'});
    }
  }
  // Never remove user records before all their objects have been verified absent.
  if (storageComplete) for(const u of c.m.users) {
    try {
      const get=await c.api.request(`/auth/v1/admin/users/${u.id}`,{as:'admin'});
      if (get.status!==404) {
        expectOk(get);
        check(get.data.id===u.id && get.data.email===u.email && get.data.app_metadata?.acessa_http_run===c.m.runId,
          'CLEANUP_USER_OWNERSHIP_MISMATCH');
        expectOk(await c.api.request(`/auth/v1/admin/users/${u.id}`,{method:'DELETE',as:'admin',body:{should_soft_delete:false}}));
        check((await c.api.request(`/auth/v1/admin/users/${u.id}`,{as:'admin'})).status===404,'CLEANUP_USER_STILL_PRESENT');
      }
      results.push({resourceId:u.id,kind:'auth',status:'ABSENCE_CONFIRMED'});
    } catch {
      results.push({resourceId:u.id,kind:'auth',status:'MANUAL_RECONCILIATION_REQUIRED'});
    }
  }
  const complete=storageComplete && results.filter(r=>r.kind==='auth' && r.status==='ABSENCE_CONFIRMED').length===2;
  c.m.cleanup.http=complete && !c.m.outcomeUnknown ? 'HTTP_ABSENCE_CONFIRMED' : 'MANUAL_RECONCILIATION_REQUIRED';
  c.m.cleanup.details=results;
  c.save();
  return c.m.cleanup.http;
}
