# Makes the installed ME start quicker (2026-12-08: it paused for a few seconds before its window appeared).
# Java can keep the code it loads in a "class cache" and map it straight back in at the next start. The packaged Java
# comes without even its own, and there is none for ME and Compose. This makes both for one installed copy:
#   runtime\bin\server\classes.jsa   Java's own         (Java writes it when asked, and stops there)
#   app\mimi.jsa                     ME and Compose   (written by one practice run: out of sight, invented demo data,
#                                                        nothing read or saved, closes itself)
# and tells that copy's ME.exe to use the second. They belong to this exact copy, so install.ps1 calls this after
# every install. If anything goes wrong nothing is switched on: ME opens as before, only slower (it also simply
# ignores a missing or damaged cache).
param([Parameter(Mandatory = $true)][string]$InstallDir)

$ErrorActionPreference = 'Stop'
$InstallDir = (Resolve-Path $InstallDir).Path
$exe = Join-Path $InstallDir 'ME.exe'
$cfg = Join-Path $InstallDir 'app\ME.cfg'
$javaCache = Join-Path $InstallDir 'runtime\bin\server\classes.jsa'
$appCache = Join-Path $InstallDir 'app\mimi.jsa'
$useLine = 'java-options=-XX:SharedArchiveFile=$APPDIR\mimi.jsa'

# The practice runs of this copy (never the user's own ME, which is not started with --practice).
function Get-PracticeRuns {
    @(Get-CimInstance Win32_Process -Filter "Name = 'ME.exe'" |
        Where-Object { $_.CommandLine -like '*--practice*' -and $_.ExecutablePath -eq $exe })
}

# One practice run with these extra Java options, waiting until it has ended by itself.
function Invoke-Practice([string]$javaOptions) {
    $before = $env:JAVA_TOOL_OPTIONS
    try {
        $env:JAVA_TOOL_OPTIONS = $javaOptions
        Start-Process -FilePath $exe -ArgumentList '--practice' -WorkingDirectory $InstallDir
    } finally {
        $env:JAVA_TOOL_OPTIONS = $before
    }
    Start-Sleep -Seconds 1
    $until = (Get-Date).AddSeconds(90)
    while ((Get-PracticeRuns).Count -gt 0) {
        if ((Get-Date) -gt $until) {
            Get-PracticeRuns | ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
            throw 'the practice run did not finish'
        }
        Start-Sleep -Milliseconds 300
    }
}

try {
    if (-not (Test-Path $exe) -or -not (Test-Path $cfg)) { throw "there is no installed ME in $InstallDir" }
    # Old ones go first (Java writes them read-only, hence -Force), and no "use it" line until a new one exists.
    Remove-Item -Force -ErrorAction SilentlyContinue $javaCache, $appCache
    $lines = @(Get-Content $cfg | Where-Object { $_ -notmatch 'SharedArchiveFile' })
    [IO.File]::WriteAllLines($cfg, [string[]]$lines)
    $last = -1
    for ($i = 0; $i -lt $lines.Count; $i++) { if ($lines[$i] -like 'java-options=*') { $last = $i } }
    if ($last -lt 0) { throw 'ME.cfg is not laid out as expected' }

    Invoke-Practice '-Xshare:dump'
    if (-not (Test-Path $javaCache)) { throw "Java's own cache was not written" }
    Invoke-Practice ('-XX:ArchiveClassesAtExit="' + $appCache + '"')
    if (-not (Test-Path $appCache) -or (Get-Item $appCache).Length -lt 5MB) { throw "ME's cache was not written" }

    $with = @($lines[0..$last]) + $useLine + @($lines | Select-Object -Skip ($last + 1))
    [IO.File]::WriteAllLines($cfg, [string[]]$with)
    Write-Host ("Start-up cache ready ({0} MB)." -f [int](((Get-Item $javaCache).Length + (Get-Item $appCache).Length) / 1MB))
} catch {
    Remove-Item -Force -ErrorAction SilentlyContinue $appCache
    Write-Host "Could not make the start-up cache: $($_.Exception.Message). ME works as before, just starts slower."
}
