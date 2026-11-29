# Verify a signed APK using the Android SDK Build Tools, then report its SHA-256.
param(
    [Parameter(Mandatory)][string]$Apk,
    [ValidatePattern('^[a-fA-F0-9]{64}$')][string]$ExpectedSha256
)

$ErrorActionPreference = 'Stop'
$apkPath = (Get-Item -LiteralPath $Apk).FullName
$root = Split-Path $PSScriptRoot
$sdk = $env:ANDROID_HOME
$localProperties = Join-Path $root 'local.properties'
if (Test-Path -LiteralPath $localProperties) {
    $localSdk = Get-Content -LiteralPath $localProperties |
        Select-String '^\s*sdk\.dir\s*[=:]\s*(.+)$' | Select-Object -Last 1
    if ($localSdk) {
        $sdk = $localSdk.Matches[0].Groups[1].Value -replace '\\([\\: =])', '$1'
    }
}
if (!$sdk) { $sdk = $env:ANDROID_SDK_ROOT }
if (!$sdk) { throw 'Set ANDROID_HOME or configure sdk.dir in local.properties.' }

$signerName = if ($IsWindows) { 'apksigner.bat' } else { 'apksigner' }
$signer = Get-ChildItem -LiteralPath (Join-Path $sdk 'build-tools') -Directory |
    Where-Object { $_.Name -match '^\d+\.\d+\.\d+$' } |
    Sort-Object { [Version]$_.Name } -Descending |
    ForEach-Object { Join-Path $_.FullName $signerName } |
    Where-Object { Test-Path -LiteralPath $_ -PathType Leaf } |
    Select-Object -First 1
if (!$signer) { throw 'Android SDK Build Tools with apksigner are required.' }

$hash = (Get-FileHash -LiteralPath $apkPath -Algorithm SHA256).Hash
if ($ExpectedSha256 -and $hash -ne $ExpectedSha256) {
    throw 'APK SHA-256 does not match the expected artifact.'
}
& $signer verify --verbose --print-certs $apkPath
if ($LASTEXITCODE -ne 0) { throw 'APK signature verification failed.' }
if ($hash -ne (Get-FileHash -LiteralPath $apkPath -Algorithm SHA256).Hash) {
    throw 'APK changed while signature verification was in progress.'
}
Write-Host "APK SHA-256 $hash"
