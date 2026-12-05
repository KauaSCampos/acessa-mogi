# Requer PowerShell 7, Docker ativo, Supabase CLI e psql no PATH.
# Cria projeto local isolado. Não usa supabase link, db push, --linked ou --remote.
[CmdletBinding()]
param()
Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$missingTools = @('docker', 'supabase', 'psql') | Where-Object { -not (Get-Command $_ -ErrorAction SilentlyContinue) }
if ($missingTools) {
    throw "Pré-requisitos ausentes: $($missingTools -join ', '). Testes SQL executados: 0. Nenhuma conexão de banco realizada."
}
$dockerEndpoint = if ($env:DOCKER_CONTEXT) {
    & docker context inspect $env:DOCKER_CONTEXT --format '{{.Endpoints.docker.Host}}'
} elseif ($env:DOCKER_HOST) {
    $env:DOCKER_HOST
} else {
    & docker context inspect --format '{{.Endpoints.docker.Host}}'
}
if ($dockerEndpoint -notmatch '^(npipe:/+\./pipe/|unix:///)' ) {
    throw 'Docker remoto/TCP não autorizado pelo runner; usar Docker Desktop/local por named pipe ou socket Unix.'
}
& docker info --format '{{.ServerVersion}}'
if ($LASTEXITCODE -ne 0) { throw 'Docker não está disponível. Nenhum SQL executado.' }

$testRoot = Join-Path ([System.IO.Path]::GetTempPath()) ('acessa-mogi-sql-' + [guid]::NewGuid().ToString('N'))
$null = New-Item -Path $testRoot -ItemType Directory
$migration = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '../migrations/202611070001_initial_schema.sql')).Path
$suite = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '001_security_integrity.sql')).Path
$migrationLog = Join-Path $testRoot 'migration.log'
$testLog = Join-Path $testRoot 'tests.log'
$startAttempted = $false
try {
    & supabase init --workdir $testRoot --yes
    if ($LASTEXITCODE -ne 0) { throw 'Falha ao inicializar projeto descartável.' }
    # Não copiar a migração antes de start: a instalação será feita exatamente
    # uma vez, por psql, após o Auth/Storage oficiais estarem inicializados.
    $startAttempted = $true
    & supabase start --workdir $testRoot
    if ($LASTEXITCODE -ne 0) { throw 'Stack local não iniciou. Nenhum teste SQL executado.' }
    $statusOutput = & supabase status --workdir $testRoot --output json
    if ($LASTEXITCODE -ne 0) { throw 'Não foi possível identificar o endpoint do projeto local recém-criado.' }
    $status = ($statusOutput -join "`n") | ConvertFrom-Json
    $endpoint = [uri]$status.DB_URL
    if ($endpoint.Scheme -notin @('postgresql', 'postgres') -or
        $endpoint.Host -notin @('127.0.0.1', 'localhost') -or $endpoint.Port -le 0) {
        throw 'Conexão recusada: somente o endpoint loopback da stack descartável é permitido.'
    }
    # hostaddr explícito também impede PGHOSTADDR herdado de redirecionar a conexão.
    $separator = if ($status.DB_URL.Contains('?')) { '&' } else { '?' }
    $localDbUrl = $status.DB_URL + $separator + 'hostaddr=127.0.0.1'
    & psql -X -A -t --dbname $localDbUrl -v ON_ERROR_STOP=1 -f $migration -o $migrationLog
    if ($LASTEXITCODE -ne 0) { throw "Migração falhou. Consultar a saída de erro e $migrationLog. Não houve aprovação." }
    & psql -X -A -t --dbname $localDbUrl -v ON_ERROR_STOP=1 -f $suite -o $testLog
    if ($LASTEXITCODE -ne 0) { throw "Suíte falhou. Consultar a saída de erro e $testLog. Não houve aprovação." }
    $countLine = Get-Content -LiteralPath $testLog | Where-Object { $_ -match '^ACESSA_TESTS_PASSED=\d+$' }
    if (@($countLine).Count -ne 1) { throw 'Suíte sem resultado final inequívoco: não considerar aprovada.' }
    Write-Output $countLine
    Write-Output 'Migração e suíte SQL concluídas na stack local. Integração HTTP/decoder e concorrência continuam separadas.'
}
finally {
    if ($startAttempted) {
        & supabase stop --workdir $testRoot
        if ($LASTEXITCODE -ne 0) { Write-Warning 'Não foi possível parar a stack descartável; usar o workdir indicado abaixo.' }
    }
    # Manter logs/config para diagnóstico; não remover diretórios ou volumes alheios.
    Write-Output "Diretório local e logs: $testRoot"
}
