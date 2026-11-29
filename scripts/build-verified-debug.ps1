# Run with PowerShell 7 and a configured Android SDK, JDK, and Python 3.
param([switch]$Offline)

$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
Push-Location $root
try {
    $wrapper = if ($IsWindows) { '.\gradlew.bat' } else { './gradlew' }
    $flags = @('--no-build-cache', '--no-watch-fs', '--no-parallel', '--max-workers=2',
        '-Pkotlin.compiler.execution.strategy=in-process', '-Pkotlin.incremental=false',
        '-Ppekmen.cloudEnabled=true', '-Ppekmen.syncEnabled=false')
    if ($Offline) { $flags += '--offline' }

    $rootPrefix = $root + [IO.Path]::DirectorySeparatorChar
    $buildPaths = @('build', 'app/build') +
        @(Get-ChildItem core, feature -Directory | ForEach-Object { Join-Path $_.FullName 'build' })
    foreach ($path in $buildPaths) {
        if (Test-Path -LiteralPath $path) {
            $entry = Get-Item -LiteralPath $path
            if (!$entry.FullName.StartsWith($rootPrefix, [StringComparison]::OrdinalIgnoreCase) -or $entry.LinkType) {
                throw 'Gradle clean would encounter an unexpected build directory.'
            }
        }
    }
    & $wrapper @flags clean :app:assembleDebug
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

    if ($IsWindows -and (Get-Command py -ErrorAction SilentlyContinue)) {
        py -3 scripts/verify-debug-apk.py
    } else {
        python3 scripts/verify-debug-apk.py
    }
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

    $apk = Join-Path $root 'app/build/outputs/apk/debug/app-debug.apk'
    & (Join-Path $PSScriptRoot 'verify-apk-signature.ps1') -Apk $apk
} finally {
    Pop-Location
}
