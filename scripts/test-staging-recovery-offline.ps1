# Runs the staging harness against mocked Auth and PostgREST responses.
$ErrorActionPreference = 'Stop'
$env:PEKMEN_STAGING_PUBLISHABLE_KEY = 'sb_publishable_fixture'
$env:PEKMEN_STAGING_FIXTURE_A_ACCESS = 'fixture-a'
$env:PEKMEN_STAGING_FIXTURE_B_ACCESS = 'fixture-b'
$script:ownerA = '10000000-0000-4000-8000-000000000001'
$script:ownerB = '20000000-0000-4000-8000-000000000002'
$script:requests = [Collections.Generic.List[string]]::new()
$script:sameAccount = $true
$script:recoveryWrites = 0

function Invoke-WebRequest {
    param([uri]$Uri, $Method, $Headers, [switch]$SkipHttpErrorCheck, $MaximumRedirection, $TimeoutSec, $Body, $ContentType)
    if ($Uri.Host -ne 'fixture.example.test' -or $MaximumRedirection -ne 0) {
        throw 'Unexpected staging request destination or redirect policy.'
    }
    $request = "$Method $($Uri.AbsolutePath)"
    $script:requests.Add($request)
    $status = 200
    $content = '[]'
    switch ($request) {
        'GET /auth/v1/user' {
            $id = if ($script:sameAccount -or $Headers.Authorization -eq 'Bearer fixture-a') {
                $script:ownerA
            } else {
                $script:ownerB
            }
            $content = @{ id = $id } | ConvertTo-Json -Compress
        }
        'POST /rest/v1/rpc/pekmen_sync_capabilities_v1' {
            $content = '{"protocolVersion":1,"recoveryWriteVersion":2,"preferencesVersion":2,"skillTargetsVersion":1}'
        }
        'POST /rest/v1/rpc/pekmen_write_account_recovery_v2' {
            if ($Body -eq '{invalid') {
                $status = 400
            } elseif ($script:recoveryWrites++ -eq 0) {
                $content = '[{"owner_user_id":"' + $script:ownerA + '","revision":2}]'
            }
        }
        'GET /rest/v1/pekmen_account_recovery' {
            if (!$Headers.Authorization) { $status = 401 }
        }
        'POST /rest/v1/pekmen_account_recovery' { $status = 403 }
        'PATCH /rest/v1/pekmen_account_recovery' { $status = 403 }
        'DELETE /rest/v1/pekmen_account_recovery' { $status = 403 }
        'POST /rest/v1/rpc/pekmen_write_account_recovery_v1' { $status = 403 }
        default { throw "Unexpected request $request" }
    }
    return @{ StatusCode = $status; Content = $content }
}

$scriptUnderTest = Join-Path $PSScriptRoot 'test-staging-recovery.ps1'
$staging = @{ StagingUrl = 'https://fixture.example.test'; ExpectedStagingHost = 'fixture.example.test' }
try {
    . $scriptUnderTest @staging
    throw 'Same-account access tokens unexpectedly passed.'
} catch {
    if ($_.Exception.Message -ne 'Use two independent synthetic staging accounts.') { throw }
}
if ($script:requests.Count -ne 2 -or ($script:requests | Where-Object { $_ -ne 'GET /auth/v1/user' })) {
    throw 'Account preflight must complete before any database requests.'
}

$script:sameAccount = $false
$script:requests.Clear()
. $scriptUnderTest @staging
if ($script:requests.Count -ne 12 -or $script:recoveryWrites -ne 2) {
    throw 'Expected the complete staging acceptance sequence.'
}
