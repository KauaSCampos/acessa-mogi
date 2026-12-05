import fs from 'node:fs';
import path from 'node:path';
import os from 'node:os';
import { fileURLToPath } from 'node:url';
import { check, CheckFailure, createManifest, validateManifest, validateTarget, cleanupSql, safeError } from './guard.mjs';
import { createApi } from './transport.mjs';
import { cases, plan } from './suite.mjs';
import { cleanupHttp } from './cleanup.mjs';

function atomicJson(file,value) {
  const tmp=file+'.tmp';fs.writeFileSync(tmp,JSON.stringify(value,null,2)+'\n',{mode:0o600});fs.renameSync(tmp,file);
}
export async function main(args) {
  if(args.length===0 || args[0]==='--plan') {
    process.stdout.write(JSON.stringify(plan(),null,2)+'\n');return;
  }
  if(args[0]==='--emit-cleanup') {
    const manifestPath=fs.realpathSync(args[1]);
    const expected=path.join(path.dirname(manifestPath),'cleanup-establishments.sql');
    check(path.resolve(args[2])===expected,'CLEANUP_OUTPUT_OVERRIDE_BLOCKED');
    const m=JSON.parse(fs.readFileSync(manifestPath,'utf8'));
    const text=cleanupSql(m);fs.writeFileSync(expected,text,{mode:0o600});return;
  }
  // No remote mode from env/.env/import. Both switches AND exact stdin ack required.
  check(['--run','--cleanup'].includes(args[0]) && args.includes('--allow-remote'),'EXPLICIT_REMOTE_SWITCH_REQUIRED');
  let stdin='';for await (const chunk of process.stdin) {stdin+=chunk;check(stdin.length<65536,'CONFIG_TOO_LARGE');}
  let config;try {config=JSON.parse(stdin);} catch {throw new CheckFailure('INVALID_STDIN_CONFIG');}
  stdin='';validateTarget(config);
  let m, directory;
  if(args[0]==='--cleanup') {
    check(typeof config.manifestPath==='string','MANIFEST_PATH_REQUIRED');
    const manifestPath=fs.realpathSync(config.manifestPath);m=JSON.parse(fs.readFileSync(manifestPath,'utf8'));
    validateManifest(m,config);directory=path.dirname(manifestPath);
    const priorReport=path.join(directory,'report.json');
    if(!fs.existsSync(priorReport) || JSON.parse(fs.readFileSync(priorReport,'utf8')).status==='RUNNING') {
      m.outcomeUnknown=true; // abrupt interruption is not a confirmed rollback
    }
  } else {
    m=createManifest(config);directory=fs.mkdtempSync(path.join(os.tmpdir(),'acessa-mogi-http-'));
  }
  const manifestPath=path.join(directory,'manifest.json');
  const reportPath=path.join(directory,args[0]==='--cleanup'?'cleanup-report.json':'report.json');
  const report={kind:'REAL_HTTP_ONLY',runId:m.runId,testRef:m.testRef,startedAt:new Date().toISOString(),
    cases:[],httpExecuted:0,passed:0,failed:0,blocked:0,notRun:0,status:'RUNNING',cleanup:'PENDING'};
  const c={config,m,api:createApi(config),save:()=>atomicJson(manifestPath,m)};
  c.save();fs.writeFileSync(path.join(directory,'cleanup-establishments.sql'),cleanupSql(m),{mode:0o600});
  process.stdout.write(`ARTIFACTS=${directory}\n`);
  try {
    if(args[0]==='--run') {
      let halted=false;
      for(const [id,fn,blocked] of cases) {
        c.caseDiagnostics=undefined;
        let outcome;
        if(blocked) {outcome={id,status:'BLOCKED',reason:blocked};report.blocked++;}
        else if(halted) {outcome={id,status:'NOT_RUN',reason:'EARLIER_CASE_FAILED'};report.notRun++;}
        else {
          report.httpExecuted++;
          try {await fn(c);outcome={id,status:'PASS'};report.passed++;}
          catch(error) {
            const code=safeError(error);outcome={id,status:'FAIL',reason:code};report.failed++;halted=true;
            if(['NETWORK_FAILURE_OUTCOME_MAY_BE_UNKNOWN','CONCURRENT_REQUEST_OUTCOME_UNKNOWN'].includes(code)) {
              m.outcomeUnknown=true;c.save();
            }
          }
        }
        if(c.caseDiagnostics) outcome.diagnostics=c.caseDiagnostics;
        report.cases.push(outcome);atomicJson(reportPath,report);
        process.stdout.write(`${outcome.status} ${id}\n`);
      }
    }
  } finally {
    try { report.cleanup=await cleanupHttp(c); }
    catch { report.cleanup='MANUAL_RECONCILIATION_REQUIRED'; }
    c.api.sessions.clear();
    report.requests=c.api.requests;report.finishedAt=new Date().toISOString();
    report.status=report.failed ? 'FAIL' : report.cleanup!=='HTTP_ABSENCE_CONFIRMED' ? 'INCOMPLETE_CLEANUP' :
      args[0]==='--cleanup' ? 'CLEANUP_ONLY_NOT_A_TEST_PASS' : 'PARTIAL_BLOCKED';
    report.sqlCleanup='PENDING_EXPLICIT_PSQL_CLEANUP';
    atomicJson(reportPath,report);
    process.stdout.write(`REPORT=${reportPath}\nSTATUS=${report.status}\nSQL_CLEANUP=PENDING\n`);
  }
  if(report.failed || report.cleanup!=='HTTP_ABSENCE_CONFIRMED') process.exitCode=1;
  // No all-integration-approved result while verifier/expiry/SQL cleanup are pending.
}
const entry=process.argv[1] && path.resolve(process.argv[1])===fileURLToPath(import.meta.url);
if(entry) main(process.argv.slice(2)).catch(error=>{
  process.stderr.write(`RUNNER_STOPPED ${safeError(error)}\n`);process.exitCode=1;
});
