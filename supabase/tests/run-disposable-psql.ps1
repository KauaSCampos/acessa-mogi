# Windows PowerShell 5.1 ou PowerShell 7. Somente psql, sem Docker/WSL/CLI.
# Não executa a migração. Senha somente pelo prompt nativo do psql (-W).
[CmdletBinding()]
param(
    [string]$PsqlPath,
    [string]$TestProjectRef,
    [string]$PrimaryProjectRef,
    [string]$SessionPoolerHost,
    [string]$RootCertificate,
    [switch]$VerifyOnly,
    [switch]$CheckClient
)
Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

if (-not $PsqlPath) {
    $foundClient = Get-Command psql.exe -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($foundClient) { $PsqlPath = $foundClient.Source }
}
if (-not $PsqlPath -or -not (Test-Path -LiteralPath $PsqlPath -PathType Leaf)) {
    throw 'psql não encontrado. Instalar somente Command Line Tools e informar -PsqlPath. SQL executado: 0; nenhuma conexão realizada.'
}
$PsqlPath = (Resolve-Path -LiteralPath $PsqlPath).Path
if ([IO.Path]::GetFileName($PsqlPath) -ine 'psql.exe') { throw 'Informar o caminho do executável psql.exe.' }
& $PsqlPath --version
if ($LASTEXITCODE -ne 0) { throw 'O cliente psql não iniciou corretamente.' }
if ($CheckClient) { return }

# Dados não secretos: perguntar somente os campos que não vieram por parâmetro.
if (-not $TestProjectRef) { $TestProjectRef = Read-Host 'Project ref do projeto DESCARTÁVEL (copiar do Dashboard)' }
if (-not $PrimaryProjectRef) { $PrimaryProjectRef = Read-Host 'Project ref do projeto PRINCIPAL (somente para BLOQUEAR; não haverá conexão com ele)' }
if (-not $SessionPoolerHost) { $SessionPoolerHost = Read-Host 'Host do Session pooler do projeto descartável' }
if (-not $RootCertificate) { $RootCertificate = Read-Host 'Caminho do certificado CA baixado do projeto descartável' }
$TestProjectRef = $TestProjectRef.Trim()
$PrimaryProjectRef = $PrimaryProjectRef.Trim()
$SessionPoolerHost = $SessionPoolerHost.Trim().ToLowerInvariant()
if ($TestProjectRef -cnotmatch '^[a-z0-9]{20}$' -or $PrimaryProjectRef -cnotmatch '^[a-z0-9]{20}$') {
    throw 'Project refs devem ser os identificadores reais de 20 caracteres minúsculos do Dashboard, não nome, URL ou chave.'
}
if ($TestProjectRef -eq $PrimaryProjectRef) { throw 'BLOQUEADO: projeto de testes coincide com o principal. Nenhuma conexão realizada.' }
if ($SessionPoolerHost -notmatch '^[a-z0-9-]+(?:\.[a-z0-9-]+)*\.pooler\.supabase\.com$') {
    throw 'Host inválido: copiar somente o hostname do Session pooler oficial (*.pooler.supabase.com), sem protocolo ou senha.'
}
if (-not (Test-Path -LiteralPath $RootCertificate -PathType Leaf)) { throw 'Certificado CA não encontrado; não desabilitar validação SSL.' }
$RootCertificate = (Resolve-Path -LiteralPath $RootCertificate).Path
$certificateQueryValue = [uri]::EscapeDataString($RootCertificate)
# Session pooler/5432 conserva sessão e suporta IPv4. Não usar Transaction/6543.
# O projeto é selecionado por postgres.<ref>, mesmo com host compartilhado.
$connection = 'postgresql://postgres.' + $TestProjectRef + '@' + $SessionPoolerHost +
    ':5432/postgres?sslmode=verify-full&sslrootcert=' + $certificateQueryValue +
    '&connect_timeout=15&gssencmode=disable&application_name=acessa_mogi_disposable_tests'

$suite = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '001_security_integrity.sql')).Path
$cleanup = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '002_verify_rollback.sql')).Path
$preflight = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '003_psql_preflight.sql')).Path
$logDirectory = Join-Path ([IO.Path]::GetTempPath()) ('acessa-mogi-psql-' + [guid]::NewGuid().ToString('N'))
$null = New-Item -Path $logDirectory -ItemType Directory
$logFile = Join-Path $logDirectory 'results.log'
Write-Output "Destino autorizado: DESCARTÁVEL $TestProjectRef; Session pooler $SessionPoolerHost`:5432; SSL verify-full."
Write-Output "Resultados: $logFile. Erros também aparecem no console; não usar Start-Transcript para registrar senha."

# Não herdar PGSERVICE/PGHOSTADDR/PGOPTIONS/PGPASSWORD etc. A senha vem de -W,
# não de URL/variável/arquivo criado pelo script. Restaurar ambiente no finally.
$savedPgEnvironment = @{}
foreach ($entry in @(Get-ChildItem Env: | Where-Object { $_.Name -match '^PG[A-Z0-9_]+$' })) {
    $savedPgEnvironment[$entry.Name] = $entry.Value
    Remove-Item -LiteralPath ('Env:' + $entry.Name)
}
try {
    # Os arquivos SQL são UTF-8; não interpretar seus acentos como WIN1252.
    $env:PGCLIENTENCODING = 'UTF8'
    $clientArguments = @('-X','-W','--dbname',$connection,
        '-v','ON_ERROR_STOP=1','-v','VERBOSITY=verbose','-P','pager=off','-A','-t',
        '--log-file',$logFile,'-c','\conninfo')
    if (-not $VerifyOnly) { $clientArguments += @('-f',$preflight,'-f',$suite) }
    $clientArguments += @('-f',$cleanup)
    # Uma invocação = uma sessão real. Arquivos integrais e na ordem indicada.
    # Sem --single-transaction: a suíte já contém seu próprio BEGIN/ROLLBACK.
    & $PsqlPath @clientArguments
    $clientExit = $LASTEXITCODE
    if ($clientExit -ne 0) {
        throw "psql terminou com código ${clientExit}: NÃO APROVADO. A sessão fechada reverte transação de testes não confirmada. Guardar o primeiro erro e executar novamente com -VerifyOnly para conferir limpeza; senha será pedida de novo."
    }
    $outputLines = @(Get-Content -LiteralPath $logFile -Encoding UTF8)
    if (-not ($outputLines | Where-Object { $_ -match '^\s*LIMPEZA_CONFIRMADA\s*\|' })) {
        throw 'NÃO APROVADO: conferência de limpeza não confirmou ausência de fixtures. Verificar results.log.'
    }
    if ($VerifyOnly) {
        Write-Output 'LIMPEZA CONFIRMADA. Modo somente conferência: não comprova aprovação de testes.'
    } else {
        $observedCounts = @($outputLines | Where-Object {
    $_ -match '^\s*ACESSA_TESTS_PASSED=131\s*$'
})

$rollbackConfirmed = @($outputLines | Where-Object {
    $_ -match '^\s*SUITE_CONCLUIDA_COM_ROLLBACK\s*\|\s*131\s*\|\s*t\s*\|'
})

if ($observedCounts.Count -ne 1 -or $rollbackConfirmed.Count -ne 1) {
    throw 'NÃO APROVADO: falta resultado integral inequívoco das 131 assertions e do rollback.'
}
        Write-Output 'EXECUÇÃO REAL: 131 assertions SQL aprovadas no projeto descartável; rollback e limpeza confirmados.'
        Write-Output 'Isso não valida HTTP/decoder/concorrência nem autoriza execução no projeto principal.'
    }
}
finally {
    Remove-Item -LiteralPath 'Env:PGCLIENTENCODING' -ErrorAction SilentlyContinue
    foreach ($name in $savedPgEnvironment.Keys) { Set-Item -LiteralPath ('Env:' + $name) -Value $savedPgEnvironment[$name] }
    Write-Output "Log de resultados preservado em $logFile. A migração principal não foi executada nem alterada."
}
