# PowerShell 7. Run against disposable staging with two synthetic authenticated users.
param(
    [Parameter(Mandatory = $true)][uri]$StagingUrl,
    [Parameter(Mandatory = $true)][string]$ExpectedStagingHost
)

$ErrorActionPreference = 'Stop'
if ($StagingUrl.Scheme -ne 'https' -or $StagingUrl.Host -ne $ExpectedStagingHost -or
    $StagingUrl.AbsolutePath -ne '/' -or $StagingUrl.Query -or $StagingUrl.Fragment -or $StagingUrl.UserInfo) {
    throw 'Use the explicitly approved HTTPS staging origin.'
}
$key = $env:PEKMEN_STAGING_PUBLISHABLE_KEY
$tokenA = $env:PEKMEN_STAGING_FIXTURE_A_ACCESS
$tokenB = $env:PEKMEN_STAGING_FIXTURE_B_ACCESS
if ($key -notmatch '^sb_publishable_[A-Za-z0-9_-]+$' -or !$tokenA -or !$tokenB -or $tokenA -eq $tokenB) {
    throw 'Supply the staging publishable key and two distinct synthetic account access tokens locally.'
}
$root = $StagingUrl.GetLeftPart([System.UriPartial]::Authority)

function Invoke-Check(
    [string]$Label, [string]$Method, [string]$Path, [string]$Token, $Body, [int[]]$Expected,
    [ValidateSet('rest', 'auth')][string]$Api = 'rest'
) {
    $headers = @{ apikey = $key }
    if ($Token) { $headers.Authorization = "Bearer $Token" }
    $request = @{
        Uri = "$root/$Api/v1/$Path"; Method = $Method; Headers = $headers
        SkipHttpErrorCheck = $true; MaximumRedirection = 0; TimeoutSec = 15
    }
    if ($null -ne $Body) { $request.ContentType = 'application/json'; $request.Body = $Body }
    try {
        $result = Invoke-WebRequest @request
    } catch {
        throw "$Label transport failed."
    }
    if ([int]$result.StatusCode -notin $Expected) {
        throw "$Label returned unexpected HTTP $($result.StatusCode)."
    }
    Write-Host "$Label passed"
    return $result.Content
}

$identityA = Invoke-Check 'Fixture A identity' GET 'user' $tokenA $null @(200) -Api auth
$identityB = Invoke-Check 'Fixture B identity' GET 'user' $tokenB $null @(200) -Api auth
$owner = [Guid]::Empty
$otherOwner = [Guid]::Empty
if (![Guid]::TryParseExact(($identityA | ConvertFrom-Json).id, 'D', [ref]$owner) -or
    ![Guid]::TryParseExact(($identityB | ConvertFrom-Json).id, 'D', [ref]$otherOwner) -or
    $owner -eq [Guid]::Empty -or $otherOwner -eq [Guid]::Empty -or $owner -eq $otherOwner) {
    throw 'Use two independent synthetic staging accounts.'
}

$fixture = @{
    display_name = 'Synthetic staging A'; username = 'fixture_alpha'; purpose = 'Study'; categories = @('STUDY')
    daily_goal_minutes = 30; weekly_goal_minutes = 150; preferred_profile_id = '01900000-0000-7000-8000-000000000001'
    focus_preferences = @{
        theme = 'SYSTEM'; rolloverHour = 4; autoStartBreaks = $false; autoStartNextFocus = $false
        customMinutes = 45; customBreakEnabled = $false; weekdayGoals = @{ '1' = 25 }; skillTopicIds = @()
    }
}
$create = @{ expected_revision = 0; payload = $fixture } | ConvertTo-Json -Depth 6 -Compress
$ready = (Invoke-Check 'Authenticated capabilities' POST 'rpc/pekmen_sync_capabilities_v1' $tokenA '{}' @(200)) |
    ConvertFrom-Json
if ($ready.protocolVersion -ne 1 -or $ready.recoveryWriteVersion -ne 2 -or $ready.preferencesVersion -ne 2 -or $ready.skillTargetsVersion -ne 1) {
    throw 'Unexpected staging protocol or recovery schema.'
}
$new = Invoke-Check 'First synthetic recovery write' POST 'rpc/pekmen_write_account_recovery_v2' $tokenA $create @(200)
$rows = @($new | ConvertFrom-Json)
if ($rows.Count -ne 1 -or $rows[0].owner_user_id -ne $owner.ToString('D') -or $rows[0].revision -ne 2) {
    throw 'Expected the first recovery revision for the verified fixture A account.'
}
$table = 'pekmen_account_recovery'
$record = "$($table)?owner_user_id=eq.$owner"
$empty = Invoke-Check 'Cross-account recovery read' GET $record $tokenB $null @(200)
if ($empty.Trim() -ne '[]') { throw 'Fixture B received a recovery row belonging to fixture A.' }
Invoke-Check 'Own direct insert denied' POST $table $tokenA '{"display_name":"Fixture"}' @(403) | Out-Null
Invoke-Check 'Own direct patch denied' PATCH $record $tokenA '{"display_name":"Fixture"}' @(403) | Out-Null
Invoke-Check 'Own direct delete denied' DELETE $record $tokenA $null @(403) | Out-Null
Invoke-Check 'Anonymous table read denied' GET $record '' $null @(401, 403) | Out-Null
Invoke-Check 'Legacy RPC unavailable' POST 'rpc/pekmen_write_account_recovery_v1' $tokenA $create @(403, 404) | Out-Null
Invoke-Check 'Malformed JSON rejected' POST 'rpc/pekmen_write_account_recovery_v2' $tokenA '{invalid' @(400) | Out-Null
$stale = Invoke-Check 'Stale revision refused' POST 'rpc/pekmen_write_account_recovery_v2' $tokenA $create @(200)
if ($stale.Trim() -ne '[]') { throw 'The stale revision changed the recovery row.' }
