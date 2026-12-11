param(
    [switch]$SkipGitleaks,
    [switch]$AllowCloudPermissions,
    [switch]$RequireManifest
)

$ErrorActionPreference = "Stop"
$RepoRoot = Resolve-Path (Join-Path $PSScriptRoot "..")
Push-Location $RepoRoot

try {
    Write-Host "==> [1/4] Checking forbidden tracked or unignored workspace files..." -ForegroundColor Cyan
    $tracked = @(git -c core.quotePath=false ls-files)
    $untracked = @(git -c core.quotePath=false ls-files --others --exclude-standard)
    $allFiles = @($tracked + $untracked | Select-Object -Unique)
    $forbiddenPattern = '(^|/)(local\.properties|\.env(\..*)?|supabase\.properties|secrets\.properties|google-services\.json)$|\.(jks|keystore|pepk|pem|key|p12|apk|aab)$'
    # Permit only the tracked, empty public configuration template; all real .env files remain forbidden.
    $templatePath = "web/.env.example"
    $emptyWebTemplate = $false
    if (($tracked -ccontains $templatePath) -and (Test-Path -LiteralPath $templatePath -PathType Leaf)) {
        $templateLines = @(Get-Content -LiteralPath $templatePath)
        $emptyWebTemplate = ($templateLines.Count -eq 2) -and
            ($templateLines[0] -ceq "NEXT_PUBLIC_SUPABASE_URL=") -and
            ($templateLines[1] -ceq "NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY=")
    }
    $forbidden = $allFiles | Where-Object {
        ($_ -match $forbiddenPattern) -and -not (($_ -ceq $templatePath) -and $emptyWebTemplate)
    }
    if ($forbidden) {
        Write-Error ("Forbidden sensitive/binary files present in repository:`n" + ($forbidden -join "`n"))
    }
    Write-Host "OK: No forbidden files tracked or staged/unignored ($($allFiles.Count) files checked)." -ForegroundColor Green

    Write-Host "==> [2/4] Scanning repository files for common secret patterns..." -ForegroundColor Cyan
    $secretRegex = '(-----BEGIN (RSA|EC|OPENSSH|DSA|PGP) PRIVATE KEY-----|SUPABASE_SERVICE_ROLE_KEY\s*=\s*["'']?[A-Za-z0-9\._-]{20,}|eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9\.[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,})'
    $allowRegex = '^(scripts/verify-security\.ps1|\.gitleaks\.toml)$'
    $secretHits = @()
    foreach ($file in $allFiles) {
        if ($file -match $allowRegex) { continue }
        if (-not (Test-Path -LiteralPath $file -PathType Leaf)) { continue }
        $matches = Select-String -LiteralPath $file -Pattern $secretRegex -AllMatches -ErrorAction SilentlyContinue
        if ($matches) { $secretHits += $matches }
    }
    if ($secretHits.Count -gt 0) {
        $details = $secretHits | ForEach-Object { "$($_.Path):$($_.LineNumber)" }
        Write-Error ("Potential secret matches detected:`n" + ($details -join "`n"))
    }
    Write-Host "OK: Zero inline secret patterns found." -ForegroundColor Green

    Write-Host "==> [3/4] Running Gitleaks (history + working tree)..." -ForegroundColor Cyan
    if (-not $SkipGitleaks) {
        $gitleaksExe = $null
        if (Get-Command gitleaks -ErrorAction SilentlyContinue) {
            $gitleaksExe = "gitleaks"
        } elseif (Test-Path "C:\Tools\Gitleaks\gitleaks.exe") {
            $gitleaksExe = "C:\Tools\Gitleaks\gitleaks.exe"
        } elseif (Test-Path "C:\Users\Pekmen\AppData\Local\Programs\Gitleaks\gitleaks.exe") {
            $gitleaksExe = "C:\Users\Pekmen\AppData\Local\Programs\Gitleaks\gitleaks.exe"
        }

        if ($null -eq $gitleaksExe) {
            Write-Error "Gitleaks is required for a local security scan. Install it or use the CI Gitleaks job."
        } else {
            & $gitleaksExe git . --log-opts=--all --config .gitleaks.toml --redact=100
            if ($LASTEXITCODE -ne 0) {
                Write-Error "Gitleaks git history scan detected a violation!"
            }
            & $gitleaksExe dir . --config .gitleaks.toml --redact=100
            if ($LASTEXITCODE -ne 0) {
                Write-Error "Gitleaks working-tree scan detected a violation!"
            }
            Write-Host "OK: Gitleaks passed (git + working directory) with 0 findings." -ForegroundColor Green
        }
    } else {
        Write-Host "Skipped Gitleaks (--SkipGitleaks)." -ForegroundColor Yellow
    }

    Write-Host "==> [4/4] Auditing merged debug AndroidManifest.xml (if built)..." -ForegroundColor Cyan
    $mergedManifest = "app\build\intermediates\merged_manifest\debug\processDebugMainManifest\AndroidManifest.xml"
    if (-not (Test-Path $mergedManifest)) {
        $mergedManifest = "app\build\intermediates\merged_manifests\debug\processDebugManifest\AndroidManifest.xml"
    }
    if (Test-Path $mergedManifest) {
        [xml]$xml = Get-Content $mergedManifest
        $androidNs = "http://schemas.android.com/apk/res/android"
        $perms = @(
            $xml.SelectNodes("/manifest/uses-permission"),
            $xml.SelectNodes("/manifest/uses-permission-sdk-23")
        ) | ForEach-Object { $_ } | ForEach-Object {
            $_.GetAttribute("name", $androidNs)
        }
        if (-not $AllowCloudPermissions -and ($perms -contains "android.permission.INTERNET")) {
            Write-Error "SECURITY VIOLATION: android.permission.INTERNET is present in offline-first merged manifest!"
        }
        if ($perms -contains "android.permission.WRITE_CALENDAR") {
            Write-Error "SECURITY VIOLATION: android.permission.WRITE_CALENDAR must never be declared!"
        }

        $appNode = $xml.SelectSingleNode("/manifest/application")
        $allowBackup = $appNode.GetAttribute("allowBackup", $androidNs)
        if ($allowBackup -ne "false") {
            Write-Error "SECURITY VIOLATION: android:allowBackup must be 'false', found '$allowBackup'."
        }
        $cleartext = $appNode.GetAttribute("usesCleartextTraffic", $androidNs)
        if ($cleartext -eq "true") {
            Write-Error "SECURITY VIOLATION: android:usesCleartextTraffic must not be 'true'."
        }
        $isDebuggable = $appNode.GetAttribute("debuggable", $androidNs)

        $exportedComponents = @()
        $tileServiceNames = @(
            "net.pekmen.one.core.platform.FocusQuickSettingsTileService",
            "net.pekmen.one.core.platform.samsung.FocusQuickSettingsTileService"
        )
        $tileServiceHasBindPerm = $false
        $matchedTileService = $null
        $requiredWidgetPermissions = @{
            "service:androidx.glance.appwidget.GlanceRemoteViewsService" = "android.permission.BIND_REMOTEVIEWS"
            "service:androidx.work.impl.background.systemjob.SystemJobService" = "android.permission.BIND_JOB_SERVICE"
            "receiver:androidx.work.impl.diagnostics.DiagnosticsReceiver" = "android.permission.DUMP"
        }
        $verifiedWidgetComponents = @()
        foreach ($tag in @("activity", "activity-alias", "service", "receiver", "provider")) {
            $nodes = $xml.SelectNodes("/manifest/application/$tag")
            foreach ($node in $nodes) {
                $exp = $node.GetAttribute("exported", $androidNs)
                $name = $node.GetAttribute("name", $androidNs)
                $perm = $node.GetAttribute("permission", $androidNs)
                if ($exp -eq "true") {
                    $component = "${tag}:${name}"
                    $exportedComponents += $component
                    if ($requiredWidgetPermissions.ContainsKey($component)) {
                        if ($perm -ne $requiredWidgetPermissions[$component]) {
                            Write-Error "SECURITY VIOLATION: $name must enforce $($requiredWidgetPermissions[$component])."
                        }
                        $verifiedWidgetComponents += $component
                    }
                    if ($tag -eq "service" -and ($tileServiceNames -contains $name)) {
                        $matchedTileService = "service:${name}"
                        $tileServiceHasBindPerm = ($perm -eq "android.permission.BIND_QUICK_SETTINGS_TILE")
                    }
                }
            }
        }
        $allowedExported = @(
            "activity:net.pekmen.one.MainActivity",
            "receiver:net.pekmen.one.core.platform.BootCompletedReceiver",
            "receiver:androidx.profileinstaller.ProfileInstallReceiver"
        )
        $allowedExported += $verifiedWidgetComponents
        if ($null -ne $matchedTileService) {
            if (-not $tileServiceHasBindPerm) {
                Write-Error "SECURITY VIOLATION: $matchedTileService must enforce BIND_QUICK_SETTINGS_TILE permission!"
            }
            $allowedExported += $matchedTileService
        }
        if ($isDebuggable -eq "true") {
            $allowedExported += "activity:androidx.compose.ui.tooling.PreviewActivity"
            $allowedExported += "activity:androidx.activity.ComponentActivity"
        }
        $unexpected = $exportedComponents | Where-Object { $allowedExported -notcontains $_ }
        if ($unexpected) {
            Write-Error ("SECURITY VIOLATION: Unexpected exported component(s): " + ($unexpected -join ", "))
        }
        Write-Host "OK: Merged manifest audited (allowBackup=false, no cleartext, minimal exported components, cloudAllowed=$AllowCloudPermissions)." -ForegroundColor Green
    } elseif ($RequireManifest) {
        throw "Merged debug manifest is missing at $mergedManifest."
    } else {
        Write-Host "Merged manifest not yet present at $mergedManifest (run assembleDebug first)." -ForegroundColor Yellow
    }
} finally {
    Pop-Location
}
