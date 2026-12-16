<#
.SYNOPSIS
    Seeds demo user accounts and ACTIVE resources for LabSlot.

.DESCRIPTION
    Registers pw.student@labslot.local, pw.faculty@labslot.local, and pw.admin@labslot.local
    via POST /api/v1/auth/register (which always creates STUDENT accounts), promotes
    FACULTY and ADMIN roles via a controlled local PostgreSQL update in container
    'labslot-postgres' database 'labslot', and creates the 5 demo ACTIVE resources via
    POST /api/v1/resources.

    Reads the demo password from $env:LABSLOT_DEMO_PASSWORD and never logs passwords or JWTs.
#>
[CmdletBinding()]
param(
    [string]$BackendUrl = 'http://localhost:8080'
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$BaseUrl = $BackendUrl.TrimEnd('/')
$PostgresContainer = 'labslot-postgres'
$PostgresDatabase = 'labslot'
$PostgresUser = 'labslot_user'

function Fail {
    param([string]$Message)
    Write-Error $Message
    exit 1
}

function Invoke-LabSlotJson {
    param(
        [Parameter(Mandatory)][string]$Method,
        [Parameter(Mandatory)][string]$Url,
        [object]$Body = $null,
        [string]$BearerToken = $null
    )

    $headers = @{ Accept = 'application/json' }
    if ($BearerToken) {
        $headers['Authorization'] = "Bearer $BearerToken"
    }

    $params = @{
        Method      = $Method
        Uri         = $Url
        Headers     = $headers
        ErrorAction = 'Stop'
    }

    if ($null -ne $Body) {
        $params['ContentType'] = 'application/json'
        $params['Body'] = ($Body | ConvertTo-Json -Depth 5 -Compress)
    }

    try {
        $response = Invoke-WebRequest @params -UseBasicParsing
        $parsed = $null
        if ($response.Content) {
            try { $parsed = $response.Content | ConvertFrom-Json } catch { $parsed = $response.Content }
        }
        return [pscustomobject]@{
            StatusCode = [int]$response.StatusCode
            Body       = $parsed
        }
    }
    catch [System.Net.WebException] {
        $webResp = $_.Exception.Response
        if (-not $webResp) {
            throw
        }
        $statusCode = [int]$webResp.StatusCode
        $rawBody = ''
        $stream = $webResp.GetResponseStream()
        if ($stream) {
            $reader = New-Object System.IO.StreamReader($stream)
            $rawBody = $reader.ReadToEnd()
            $reader.Dispose()
        }
        $parsed = $null
        if ($rawBody) {
            try { $parsed = $rawBody | ConvertFrom-Json } catch { $parsed = $rawBody }
        }
        return [pscustomobject]@{
            StatusCode = $statusCode
            Body       = $parsed
        }
    }
}

# 1. Validate LABSLOT_DEMO_PASSWORD without ever printing it
$demoPassword = $env:LABSLOT_DEMO_PASSWORD
if ([string]::IsNullOrWhiteSpace($demoPassword)) {
    Fail 'LABSLOT_DEMO_PASSWORD environment variable is not set. Set it before running seed-demo-data.ps1.'
}
if ($demoPassword.Length -lt 8) {
    Fail 'LABSLOT_DEMO_PASSWORD must be at least 8 characters to satisfy backend registration validation.'
}
$utf8Bytes = [System.Text.Encoding]::UTF8.GetByteCount($demoPassword)
if ($utf8Bytes -gt 72) {
    Fail "LABSLOT_DEMO_PASSWORD must not exceed 72 UTF-8 bytes (current: $utf8Bytes bytes)."
}

# 2. Verify Docker PostgreSQL container is available for role promotion
if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
    Fail 'Docker CLI was not found on PATH.'
}
$pgRunning = & docker inspect --format '{{.State.Running}}' $PostgresContainer 2>$null
if ($LASTEXITCODE -ne 0 -or $pgRunning.Trim() -ne 'true') {
    Fail "PostgreSQL container '$PostgresContainer' is not running. Start local infrastructure first."
}

# 3. Register accounts via public API (all start as STUDENT)
$accounts = @(
    @{ Name = 'PW Student'; Email = 'pw.student@labslot.local'; TargetRole = 'STUDENT' },
    @{ Name = 'PW Faculty'; Email = 'pw.faculty@labslot.local'; TargetRole = 'FACULTY' },
    @{ Name = 'PW Admin';   Email = 'pw.admin@labslot.local';   TargetRole = 'ADMIN' }
)

Write-Host "Seeding demo accounts against $BaseUrl..." -ForegroundColor Cyan
foreach ($acct in $accounts) {
    $regPayload = @{
        name     = $acct.Name
        email    = $acct.Email
        password = $demoPassword
    }
    $res = Invoke-LabSlotJson -Method 'POST' -Url "$BaseUrl/api/v1/auth/register" -Body $regPayload
    if ($res.StatusCode -eq 201) {
        Write-Host "  [CREATED] Registered $($acct.Email) (initial role: STUDENT)" -ForegroundColor Green
    }
    elseif ($res.StatusCode -eq 409) {
        Write-Host "  [EXISTS]  Account $($acct.Email) already registered (HTTP 409); checking role and credentials..." -ForegroundColor Yellow
    }
    else {
        $msg = if ($res.Body -and $res.Body.message) { $res.Body.message } else { "HTTP $($res.StatusCode)" }
        Fail "Failed to register $($acct.Email): $msg"
    }
}

# 4. Promote FACULTY and ADMIN roles via controlled local PostgreSQL update
Write-Host 'Applying controlled role assignments in local PostgreSQL...' -ForegroundColor Cyan
foreach ($acct in $accounts) {
    $emailLiteral = $acct.Email.Replace("'", "''")
    $roleLiteral = $acct.TargetRole

    if ($roleLiteral -ne 'STUDENT') {
        $updateSql = "UPDATE users SET role = '$roleLiteral' WHERE LOWER(email) = LOWER('$emailLiteral') AND role <> '$roleLiteral';"
        $updateSql | & docker exec -i $PostgresContainer psql -v ON_ERROR_STOP=1 -U $PostgresUser -d $PostgresDatabase | Out-Null
        if ($LASTEXITCODE -ne 0) {
            Fail "Failed to promote $($acct.Email) to $roleLiteral in PostgreSQL."
        }
    }

    $verifySql = "SELECT role FROM users WHERE LOWER(email) = LOWER('$emailLiteral');"
    $actualRole = & docker exec $PostgresContainer psql -t -A -v ON_ERROR_STOP=1 -U $PostgresUser -d $PostgresDatabase -c $verifySql
    if ($LASTEXITCODE -ne 0) {
        Fail "Failed to verify role for $($acct.Email) in PostgreSQL."
    }
    $actualRoleTrimmed = ($actualRole | Out-String).Trim()
    if ($actualRoleTrimmed -cne $roleLiteral) {
        Fail "Role mismatch for $($acct.Email): expected '$roleLiteral', found '$actualRoleTrimmed'."
    }
    Write-Host "  [ROLE OK] $($acct.Email) -> $actualRoleTrimmed" -ForegroundColor Green
}

# 5. Authenticate as Admin to obtain a short-lived token (never logged)
$adminLogin = Invoke-LabSlotJson -Method 'POST' -Url "$BaseUrl/api/v1/auth/login" -Body @{
    email    = 'pw.admin@labslot.local'
    password = $demoPassword
}
if ($adminLogin.StatusCode -ne 200 -or -not $adminLogin.Body -or -not $adminLogin.Body.accessToken) {
    $msg = if ($adminLogin.Body -and $adminLogin.Body.message) { $adminLogin.Body.message } else { "HTTP $($adminLogin.StatusCode)" }
    Fail "Admin login failed for pw.admin@labslot.local ($msg). If the account already existed with a different password, reset the demo database first."
}
$adminToken = [string]$adminLogin.Body.accessToken

# 6. Fetch existing resources across all pages so seeding is repeatable
$existingByName = @{}
$page = 0
do {
    $listRes = Invoke-LabSlotJson -Method 'GET' -Url "$BaseUrl/api/v1/resources?page=$page&size=100&sort=id,asc" -BearerToken $adminToken
    if ($listRes.StatusCode -ne 200 -or -not $listRes.Body) {
        Fail "Failed to list existing resources (HTTP $($listRes.StatusCode))."
    }
    foreach ($item in $listRes.Body.content) {
        if (-not $existingByName.ContainsKey($item.name)) {
            $existingByName[$item.name] = $item
        }
    }
    $isLast = [bool]$listRes.Body.last
    $page++
} while (-not $isLast)

# 7. Create predefined ACTIVE demo resources
$desiredResources = @(
    @{
        name        = 'Computer Science Lab'
        category    = 'LAB'
        description = 'Primary computer science teaching laboratory with workstations and projection.'
    },
    @{
        name        = 'Projector - Seminar Hall'
        category    = 'PROJECTOR'
        description = 'High-lumen 4K laser projector installed in the main seminar hall.'
    },
    @{
        name        = 'Laptop Inventory'
        category    = 'LAPTOP'
        description = 'Departmental loaner laptops configured for coursework and lab sessions.'
    },
    @{
        name        = 'Media Camera'
        category    = 'CAMERA'
        description = '4K mirrorless camera kit for lecture capture and media projects.'
    },
    @{
        name        = 'PW E2E Optics Lab'
        category    = 'LAB'
        description = 'Optics laboratory bench available for demonstrations and E2E verification.'
    }
)

Write-Host 'Seeding demo resources...' -ForegroundColor Cyan
foreach ($resSpec in $desiredResources) {
    if ($existingByName.ContainsKey($resSpec.name)) {
        $existing = $existingByName[$resSpec.name]
        if ($existing.category -cne $resSpec.category -or $existing.status -cne 'ACTIVE') {
            Fail "Conflict for existing resource '$($resSpec.name)' (id=$($existing.id)): expected category=$($resSpec.category), status=ACTIVE, found category=$($existing.category), status=$($existing.status)."
        }
        Write-Host "  [EXISTS]  $($resSpec.name) (id=$($existing.id), category=$($existing.category), status=$($existing.status))" -ForegroundColor Yellow
        continue
    }

    $createRes = Invoke-LabSlotJson -Method 'POST' -Url "$BaseUrl/api/v1/resources" -Body $resSpec -BearerToken $adminToken
    if ($createRes.StatusCode -ne 201 -or -not $createRes.Body) {
        $msg = if ($createRes.Body -and $createRes.Body.message) { $createRes.Body.message } else { "HTTP $($createRes.StatusCode)" }
        Fail "Failed to create resource '$($resSpec.name)': $msg"
    }
    if ($createRes.Body.status -cne 'ACTIVE') {
        Fail "Resource '$($resSpec.name)' was created with unexpected status '$($createRes.Body.status)'."
    }
    Write-Host "  [CREATED] $($createRes.Body.name) (id=$($createRes.Body.id), category=$($createRes.Body.category), status=$($createRes.Body.status))" -ForegroundColor Green
}

Write-Host 'Demo seed completed successfully.' -ForegroundColor Green
exit 0
