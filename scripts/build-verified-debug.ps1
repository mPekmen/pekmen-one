# Run with PowerShell 7 and a configured Android SDK, JDK, and Python 3.
param([switch]$Offline, [switch]$ConfiguredPreview)

$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
Push-Location $root
try {
    $wrapper = if ($IsWindows) { '.\gradlew.bat' } else { './gradlew' }
    $flags = @('--no-build-cache', '--no-watch-fs', '--no-parallel', '--max-workers=2',
        '-Pkotlin.compiler.execution.strategy=in-process', '-Pkotlin.incremental=false',
        '-Ppekmen.cloudEnabled=true', '-Ppekmen.syncEnabled=false')
    if ($Offline) { $flags += '--offline' }
    if ($ConfiguredPreview) {
        $url = $env:PEKMEN_PREVIEW_SUPABASE_URL
        $key = $env:PEKMEN_PREVIEW_SUPABASE_PUBLISHABLE_KEY
        $hostName = $env:PEKMEN_PREVIEW_AUTH_REDIRECT_HOST
        if ($url -cnotmatch '^https://[a-z0-9-]+\.supabase\.co/?$') {
            throw 'A valid HTTPS Supabase preview project URL is required.'
        }
        if ($key -cnotmatch '^sb_publishable_[A-Za-z0-9_-]+$') {
            throw 'Only a public Supabase publishable key is accepted for preview builds.'
        }
        if ($hostName -notmatch '^[a-z0-9](?:[a-z0-9-]*[a-z0-9])?(?:\.[a-z0-9](?:[a-z0-9-]*[a-z0-9])?)+$' -or
            $hostName -match '\.invalid$') {
            throw 'A valid preview authentication redirect hostname is required.'
        }
        $flags += @("-Ppekmen.supabaseUrl=$url", "-Ppekmen.supabasePublishableKey=$key",
            "-Ppekmen.authRedirectHost=$hostName")
    }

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
    if ($ConfiguredPreview) {
        $env:PEKMEN_PREVIEW_REQUIRED = 'true'
        & $wrapper @flags :app:testDebugUnitTest --tests net.pekmen.one.AccountGateLaunchTest
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    }
    & (Join-Path $PSScriptRoot 'verify-apk-signature.ps1') -Apk $apk
} finally {
    Pop-Location
}
