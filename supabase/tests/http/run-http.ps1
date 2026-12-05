# Default Plan is strictly offline. Run/Cleanup require explicit -AllowRemote.
[CmdletBinding()]
param(
    [ValidateSet('Plan','Offline','Run','Cleanup')][string]$Mode='Plan',
    [switch]$AllowRemote,
    [string]$TestProjectRef,
    [string]$PrimaryProjectRef,
    [string]$ManifestPath
)
Set-StrictMode -Version Latest
$ErrorActionPreference='Stop'
$node=(Get-Command node.exe -CommandType Application -ErrorAction Stop).Source
$entry=Join-Path $PSScriptRoot 'run.mjs'
if ($Mode -eq 'Plan') { & $node $entry --plan; exit $LASTEXITCODE }
if ($Mode -eq 'Offline') { & $node --test (Join-Path $PSScriptRoot 'offline.test.mjs'); exit $LASTEXITCODE }
if (-not $AllowRemote) { throw 'Bloqueado: Run/Cleanup exigem -AllowRemote e autorização explícita do usuário.' }
if (-not $TestProjectRef) { $TestProjectRef=Read-Host 'Project ref DESCARTÁVEL' }
if (-not $PrimaryProjectRef) { $PrimaryProjectRef=Read-Host 'Project ref PRINCIPAL (somente bloqueio)' }
if ($TestProjectRef -cnotmatch '^[a-z0-9]{20}$' -or $PrimaryProjectRef -cnotmatch '^[a-z0-9]{20}$' -or $TestProjectRef -eq $PrimaryProjectRef) {
    throw 'IDs inválidos ou projeto principal escolhido. Nenhuma conexão realizada.'
}
$ack=Read-Host "Confirme o destino digitando SOMENTE TESTE $TestProjectRef"
if ($ack -cne "SOMENTE TESTE $TestProjectRef") { throw 'Destino não confirmado; nenhuma conexão.' }
if ($Mode -eq 'Cleanup') {
    if (-not $ManifestPath) { $ManifestPath=Read-Host 'Caminho do manifest.json desta execução' }
    $ManifestPath=(Resolve-Path -LiteralPath $ManifestPath).Path
}
$publicSecure=Read-Host 'Publishable key (ou anon legada) DO DESCARTÁVEL' -AsSecureString
$adminSecure=Read-Host 'Secret key (ou service_role legada) DO DESCARTÁVEL; somente runner confiável' -AsSecureString
function Read-InMemory([Security.SecureString]$Value) {
    $ptr=[Runtime.InteropServices.Marshal]::SecureStringToBSTR($Value)
    try { return [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
    finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
}
$config=@{testRef=$TestProjectRef;primaryRef=$PrimaryProjectRef;ack=$ack;allowRemote=$true;
    publicKey=(Read-InMemory $publicSecure);adminKey=(Read-InMemory $adminSecure);manifestPath=$ManifestPath}
$start=New-Object Diagnostics.ProcessStartInfo
$start.FileName=$node
$remoteFlag=if ($Mode -eq 'Cleanup') { '--cleanup' } else { '--run' }
$start.Arguments='"'+$entry+'" '+$remoteFlag+' --allow-remote'
$start.UseShellExecute=$false
$start.CreateNoWindow=$true
$start.RedirectStandardInput=$true
$start.RedirectStandardOutput=$true
$start.RedirectStandardError=$true
$start.StandardInputEncoding=New-Object Text.UTF8Encoding($false)
$start.StandardOutputEncoding=New-Object Text.UTF8Encoding($false)
$start.StandardErrorEncoding=New-Object Text.UTF8Encoding($false)
$process=New-Object Diagnostics.Process
$process.StartInfo=$start
$childStarted=$false
try {
    $null=$process.Start()
    $childStarted=$true
    $stdoutTask=$process.StandardOutput.ReadToEndAsync()
    $stderrTask=$process.StandardError.ReadToEndAsync()
    # Credentials travel in an anonymous stdin pipe, not args, environment or disk.
    $process.StandardInput.Write(($config | ConvertTo-Json -Compress))
    $process.StandardInput.Close()
    $config.publicKey=$null;$config.adminKey=$null
    $process.WaitForExit()
    Write-Output $stdoutTask.GetAwaiter().GetResult()
    $stderrText=$stderrTask.GetAwaiter().GetResult()
    if ($stderrText) { Write-Output $stderrText }
    if ($process.ExitCode -ne 0) { throw 'Execução falhou/inconclusiva; conferir report.json e manifest.json. Não considerar aprovada.' }
}
finally {
    if ($childStarted -and -not $process.HasExited) {
        $process.Kill()
        Write-Warning 'Runner interrompido: resultado remoto desconhecido. Preservar manifesto e reconciliar fixtures antes da limpeza SQL.'
    }
    $config.publicKey=$null;$config.adminKey=$null
    $publicSecure.Dispose();$adminSecure.Dispose();$process.Dispose()
}
