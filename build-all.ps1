param(
    [string[]]$Targets = @(
        'fabric-1.20.1',
        'forge-1.20.1',
        'neoforge-1.20.4',
        'fabric-1.21.1',
        'neoforge-1.21.1',
        'forge-1.21.1'
    ),
    [string]$GradleBin = '',
    [string]$Version = ''
)

$ErrorActionPreference = 'Stop'
$Root = $PSScriptRoot

if (-not $GradleBin) {
    if (Test-Path (Join-Path $Root 'gradlew.bat')) {
        $GradleBin = Join-Path $Root 'gradlew.bat'
    } elseif (Get-Command gradle -ErrorAction SilentlyContinue) {
        $GradleBin = 'gradle'
    } else {
        throw "Neither gradlew.bat nor 'gradle' on PATH was found."
    }
}

$verArgs = @()
if ($Version) {
    $verArgs = @("-Pmod_version=$Version")
}

Write-Host '=== Running core unit tests ===' -ForegroundColor Cyan
& $GradleBin -p (Join-Path $Root 'core') test --no-daemon @verArgs
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

$DistDir = Join-Path $Root 'dist'
New-Item -ItemType Directory -Force -Path $DistDir | Out-Null

foreach ($target in $Targets) {
    Write-Host "=== Building $target ===" -ForegroundColor Cyan
    $targetDir = Join-Path $Root $target
    & $GradleBin -p $targetDir build --no-daemon @verArgs
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

    $libsDir = Join-Path $targetDir 'build\libs'
    $jars = Get-ChildItem -Path $libsDir -Filter 'KeyCleaner-*.jar' |
        Where-Object { $_.Name -notmatch '(-sources|-dev|-javadoc)\.jar$' }
    foreach ($jar in $jars) {
        Copy-Item -Force $jar.FullName (Join-Path $DistDir $jar.Name)
        Write-Host "Copied -> dist/$($jar.Name)" -ForegroundColor Green
    }
}

Write-Host ''
Write-Host '=== Build complete. Output JARs in dist/ ===' -ForegroundColor Green
Get-ChildItem $DistDir -Filter '*.jar' | Select-Object Name, Length
