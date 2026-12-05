# Executar somente APÓS autorização remota e cleanup HTTP confirmado.
# Nenhuma migração/regrant/DELETE de Storage; senha pelo psql -W.
[CmdletBinding()]
param(
    [Parameter(Mandatory=$true)][string]$ManifestPath,
    [Parameter(Mandatory=$true)][string]$PrimaryProjectRef,
    [Parameter(Mandatory=$true)][string]$SessionPoolerHost,
    [Parameter(Mandatory=$true)][string]$RootCertificate,
    [string]$PsqlPath,
    [switch]$AllowRemoteCleanup
)
Set-StrictMode -Version Latest
$ErrorActionPreference='Stop'
if (-not $AllowRemoteCleanup) { throw 'Cleanup remoto bloqueado sem -AllowRemoteCleanup e autorização.' }
$ManifestPath=(Resolve-Path -LiteralPath $ManifestPath).Path
$m=Get-Content -LiteralPath $ManifestPath -Raw -Encoding UTF8 | ConvertFrom-Json
if ($m.testRef -cnotmatch '^[a-z0-9]{20}$' -or $PrimaryProjectRef -cnotmatch '^[a-z0-9]{20}$' -or
    $m.testRef -eq $PrimaryProjectRef -or $m.primaryRef -ne $PrimaryProjectRef) { throw 'Projeto/manifesto não autorizado.' }
if ($m.cleanup.http -ne 'HTTP_ABSENCE_CONFIRMED') { throw 'Resolver/reconciliar limpeza HTTP antes de apagar locais.' }
if ($SessionPoolerHost -notmatch '^[a-zA-Z0-9-]+(?:\.[a-zA-Z0-9-]+)*\.pooler\.supabase\.com$') { throw 'Host inválido do Session pooler.' }
if (-not $PsqlPath) { $PsqlPath=(Get-Command psql.exe -CommandType Application -ErrorAction Stop).Source }
$PsqlPath=(Resolve-Path -LiteralPath $PsqlPath).Path
if ([IO.Path]::GetFileName($PsqlPath) -ine 'psql.exe') { throw 'Executável inválido.' }
$cert=(Resolve-Path -LiteralPath $RootCertificate).Path
$node=(Get-Command node.exe -CommandType Application -ErrorAction Stop).Source
$sql=Join-Path (Split-Path -Parent $ManifestPath) 'cleanup-establishments.sql'
# Regenerar de IDs validados; nunca executar um .sql arbitrário do manifesto.
& $node (Join-Path $PSScriptRoot 'run.mjs') --emit-cleanup $ManifestPath $sql
if ($LASTEXITCODE -ne 0) { throw 'Manifesto inválido; nenhuma conexão SQL.' }
$testRef=$m.testRef
$ack=Read-Host "Digite LIMPAR TESTE $testRef para limpar somente fixtures desta execução"
if ($ack -cne "LIMPAR TESTE $testRef") { throw 'Cleanup cancelado.' }
$conn='postgresql://postgres.'+$testRef+'@'+$SessionPoolerHost+':5432/postgres?sslmode=verify-full&sslrootcert='+
    [uri]::EscapeDataString($cert)+'&connect_timeout=15&gssencmode=disable'
$log=Join-Path (Split-Path -Parent $ManifestPath) 'sql-cleanup.log'
$saved=@{}
foreach ($e in @(Get-ChildItem Env: | Where-Object {$_.Name -match '^PG[A-Z0-9_]+$'})) {
    $saved[$e.Name]=$e.Value;Remove-Item -LiteralPath ('Env:'+$e.Name)
}
try {
    $env:PGCLIENTENCODING='UTF8'
    & $PsqlPath -X -W --dbname $conn -v ON_ERROR_STOP=1 -P pager=off -A -t -f $sql -o $log
    if ($LASTEXITCODE -ne 0) { throw 'Cleanup SQL falhou; não declarar limpeza completa.' }
    if (-not (Get-Content -LiteralPath $log -Encoding UTF8 | Where-Object {$_ -match '^HTTP_FIXTURE_CLEANUP_CONFIRMED$'})) {
        throw 'Confirmação de limpeza não encontrada.'
    }
    $m.cleanup.sql='SQL_ABSENCE_CONFIRMED'
    $updatedManifest=($m | ConvertTo-Json -Depth 20)+[Environment]::NewLine
    [IO.File]::WriteAllText($ManifestPath,$updatedManifest,(New-Object Text.UTF8Encoding($false)))
    Write-Output 'Limpeza das fixtures confirmada. Isso não aprova cenários bloqueados nem altera status de testes.'
}
finally {
    Remove-Item -LiteralPath 'Env:PGCLIENTENCODING' -ErrorAction SilentlyContinue
    foreach ($k in $saved.Keys) { Set-Item -LiteralPath ('Env:'+$k) -Value $saved[$k] }
}
