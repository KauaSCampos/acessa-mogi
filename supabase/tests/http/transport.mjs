import { check, CheckFailure, safeUrl, validateTarget } from './guard.mjs';

export function createApi(config) {
  const origin = validateTarget(config);
  const sessions = new Map();
  let requests = 0;
  async function request(path, {as='anon',method='GET',body,headers={},bytes=false,rawBody=false}={}) {
    const url = safeUrl(origin, path);
    check(++requests <= 600, 'REQUEST_BUDGET_EXCEEDED');
    const key = as === 'admin' ? config.adminKey : config.publicKey;
    const h = {apikey:key, ...headers};
    if (as === 'admin' && key.startsWith('eyJ')) h.Authorization = `Bearer ${key}`;
    else if (sessions.has(as)) h.Authorization = `Bearer ${sessions.get(as).access_token}`;
    else if (as === 'anon' && key.startsWith('eyJ')) h.Authorization = `Bearer ${key}`;
    // Explicit invalid-token tests may override only the token, never the URL.
    if (headers.Authorization) h.Authorization = headers.Authorization;
    if (body !== undefined && !rawBody) h['Content-Type'] = 'application/json';
    let res;
    try {
      res = await fetch(url, {method,headers:h,body:body === undefined ? undefined : rawBody ? body : JSON.stringify(body),
        redirect:'error',signal:AbortSignal.timeout(25_000)});
    } catch {
      // A timed-out mutation may have committed. No automatic mutation retries.
      throw new CheckFailure('NETWORK_FAILURE_OUTCOME_MAY_BE_UNKNOWN');
    }
    if (res.status>=500 && method!=='GET') throw new CheckFailure('NETWORK_FAILURE_OUTCOME_MAY_BE_UNKNOWN');
    let raw;
    try { raw=bytes ? Buffer.from(await res.arrayBuffer()) : await res.text(); }
    catch { throw new CheckFailure('NETWORK_FAILURE_OUTCOME_MAY_BE_UNKNOWN'); }
    if (bytes) return {ok:res.ok,status:res.status,bytes:raw};
    const text = raw;
    let data = null;
    if (text) {
      try { data = JSON.parse(text); } catch { throw new CheckFailure('NON_JSON_HTTP_RESPONSE'); }
    }
    return {ok:res.ok,status:res.status,data};
  }
  return {
    request, sessions, origin,
    rpc: (name,body,as='A',headers={}) => request(`/rest/v1/rpc/${name}`,{method:'POST',body,as,headers}),
    rows: (name,query='',as='A') => request(`/rest/v1/${name}${query ? '?'+query : ''}`,{as}),
    get requests() { return requests; }
  };
}

export function expectOk(r) { check(r.ok, `HTTP_SUCCESS_REQUIRED_STATUS_${r.status}`); return r; }
export function expectInvalidTokenRejected(r, record = () => {}) {
  // Never copy arbitrary error text, identities, headers or tokens into reports.
  const expectedCodes = ['bad_jwt', 'no_authorization', 'not_authenticated', 'session_not_found', 'user_not_found'];
  const errorCode = expectedCodes.includes(r.data?.error_code) ? r.data.error_code : 'UNEXPECTED_OR_MISSING';
  record({status:r.status, errorCode});
  const hasIdentity = [r.data?.id, r.data?.user?.id].some(id => typeof id === 'string' && id.length > 0);
  check(!r.ok && r.status !== 200 && !hasIdentity, 'INVALID_JWT_SECURITY_FAILURE');
  check(r.status !== 429 && !(r.status >= 500 && r.status <= 599), 'INVALID_JWT_OPERATIONAL_BLOCKED');
  // This scenario sends a malformed bearer, so only bad_jwt proves the expected rejection.
  check([401,403].includes(r.status) && errorCode === 'bad_jwt', 'INVALID_JWT_UNEXPECTED_REJECTION');
}
export function expectDbError(r, statuses, code) {
  const observed=/^[A-Z0-9]{5,12}$/.test(r.data?.code ?? '') ? r.data.code : 'UNSPECIFIED';
  check(!r.ok && statuses.includes(r.status) && r.data?.code === code,
    `HTTP_OR_SQLSTATE_MISMATCH_STATUS_${r.status}_CODE_${observed}`);
  check(typeof r.data.message === 'string' && 'details' in r.data && 'hint' in r.data, 'ERROR_JSON_SHAPE_MISMATCH');
}
export async function parallel(count, fn) {
  // All workers wait on one barrier before issuing real HTTP requests.
  // Simultaneous clients do not prove a specific internal DB scheduling order.
  let release;
  const barrier = new Promise(resolve => { release = resolve; });
  const work = Array.from({length:count},(_,i)=>(async()=>{await barrier;return fn(i);})());
  release();
  const results = await Promise.allSettled(work);
  if (results.some(r=>r.status==='rejected')) throw new CheckFailure('CONCURRENT_REQUEST_OUTCOME_UNKNOWN');
  return results.map(r=>r.value);
}
