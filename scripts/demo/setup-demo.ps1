<#
.SYNOPSIS
    One-command orchestrator to prepare a clean, reproducible LabSlot faculty demo environment.

.DESCRIPTION
    1. Validates LABSLOT_DEMO_PASSWORD and Docker containers (labslot-postgres, labslot-rabbitmq).
    2. Invokes reset-demo-db.ps1 (requires typing RESET-LABSLOT-DEMO).
    3. Waits for the Spring Boot backend to be running and Flyway V1-V5 migrations to be applied.
    4. Invokes seed-demo-data.ps1 to register accounts, promote roles, and create ACTIVE resources.
    5. Verifies login for all 3 accounts, actuator health (authenticated), and all 5 ACTIVE resources.
    6. Prints a concise summary without exposing passwords or JWTs.
#>
[CmdletBinding()]
param(
    [string]$BackendUrl = 'http://localhost:8080',
    [int]$WaitTimeoutSeconds = 120
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$ScriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$ResetScript = Join-Path $ScriptDir 'reset-demo-db.ps1'
$SeedScript = Join-Path $ScriptDir 'seed-demo-data.ps1'
$BaseUrl = $BackendUrl.TrimEnd('/')
$PostgresContainer = 'labslot-postgres'
$RabbitContainer = 'labslot-rabbitmq'
$PostgresDatabase = 'labslot'
$PostgresUser = 'labslot_user'

function Fail {
    param([string]$Message)
    Write-Error $Message
    exit 1
}

function Test-BackendEndpoint {
    param([string]$Url)
    try {
        $resp = Invoke-WebRequest -Uri $Url -Method 'GET' -UseBasicParsing -TimeoutSec 3 -ErrorAction Stop
        return [int]$resp.StatusCode
    }
    catch [System.Net.WebException] {
        if ($_.Exception.Response) {
            return [int]$_.Exception.Response.StatusCode
        }
        return 0
    }
    catch {
        return 0
    }
}

function Test-FlywayApplied {
    $sql = "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = 'public' AND table_name = 'flyway_schema_history';"
    $tableExists = & docker exec $PostgresContainer psql -t -A -U $PostgresUser -d $PostgresDatabase -c $sql 2>$null
    if ($LASTEXITCODE -ne 0 -or ($tableExists | Out-String).Trim() -ne '1') {
        return $false
    }
    $countSql = "SELECT COUNT(*) FROM flyway_schema_history WHERE success = true;"
    $appliedCount = & docker exec $PostgresContainer psql -t -A -U $PostgresUser -d $PostgresDatabase -c $countSql 2>$null
    if ($LASTEXITCODE -ne 0) {
        return $false
    }
    $countInt = 0
    if ([int]::TryParse(($appliedCount | Out-String).Trim(), [ref]$countInt)) {
        return ($countInt -ge 5)
    }
    return $false
}

function Invoke-JsonPost {
    param(
        [string]$Url,
        [object]$Body
    )
    $json = $Body | ConvertTo-Json -Depth 5 -Compress
    try {
        $resp = Invoke-WebRequest -Uri $Url -Method 'POST' -ContentType 'application/json' -Body $json -UseBasicParsing -ErrorAction Stop
        return [pscustomobject]@{
            StatusCode = [int]$resp.StatusCode
            Body       = ($resp.Content | ConvertFrom-Json)
        }
    }
    catch [System.Net.WebException] {
        $webResp = $_.Exception.Response
        if (-not $webResp) { throw }
        $raw = ''
        $stream = $webResp.GetResponseStream()
        if ($stream) {
            $reader = New-Object System.IO.StreamReader($stream)
            $raw = $reader.ReadToEnd()
            $reader.Dispose()
        }
        $parsed = $null
        if ($raw) { try { $parsed = $raw | ConvertFrom-Json } catch { $parsed = $raw } }
        return [pscustomobject]@{
            StatusCode = [int]$webResp.StatusCode
            Body       = $parsed
        }
    }
}

# 1. Pre-flight: Validate LABSLOT_DEMO_PASSWORD before resetting anything
$demoPassword = $env:LABSLOT_DEMO_PASSWORD
if ([string]::IsNullOrWhiteSpace($demoPassword)) {
    Fail 'LABSLOT_DEMO_PASSWORD environment variable is not set. Set it before running setup-demo.ps1.'
}
if ($demoPassword.Length -lt 8 -or [System.Text.Encoding]::UTF8.GetByteCount($demoPassword) -gt 72) {
    Fail 'LABSLOT_DEMO_PASSWORD must be between 8 characters and 72 UTF-8 bytes.'
}

# 2. Verify Docker and required containers
if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
    Fail 'Docker CLI was not found on PATH.'
}

foreach ($container in @($PostgresContainer, $RabbitContainer)) {
    $running = & docker inspect --format '{{.State.Running}}' $container 2>$null
    if ($LASTEXITCODE -ne 0 -or $running.Trim() -ne 'true') {
        Fail "Required container '$container' is not running. Start local infrastructure with 'docker compose up -d'."
    }
}

$pgHealth = & docker inspect --format '{{if .State.Health}}{{.State.Health.Status}}{{else}}none{{end}}' $PostgresContainer 2>$null
if ($LASTEXITCODE -ne 0 -or ($pgHealth.Trim() -ne 'healthy' -and $pgHealth.Trim() -ne 'none')) {
    Fail "PostgreSQL container '$PostgresContainer' is not healthy (status: '$($pgHealth.Trim())')."
}
Write-Host "Docker containers verified: $PostgresContainer (healthy), $RabbitContainer (running)." -ForegroundColor Green

# 3. Reset the local labslot database (prompts for RESET-LABSLOT-DEMO)
& $ResetScript
if ($LASTEXITCODE -ne 0) {
    Fail 'Database reset aborted or failed.'
}

# 4. Wait for Spring Boot backend readiness + Flyway migrations
$healthUrl = "$BaseUrl/actuator/health"
$initialStatus = Test-BackendEndpoint -Url $healthUrl
$flywayReady = Test-FlywayApplied

if ($initialStatus -ne 0 -and -not $flywayReady) {
    Write-Host ''
    Write-Host 'Spring Boot is already running, but Flyway has not applied V1-V5 to the newly reset schema.' -ForegroundColor Yellow
    Write-Host 'Please RESTART the Spring Boot backend now (e.g., Ctrl+C and .\mvnw.cmd spring-boot:run in backend/).' -ForegroundColor Yellow
}
elseif ($initialStatus -eq 0) {
    Write-Host ''
    Write-Host "Backend is not reachable at $healthUrl." -ForegroundColor Yellow
    Write-Host 'Please start the Spring Boot backend in another terminal (cd backend; .\mvnw.cmd spring-boot:run).' -ForegroundColor Yellow
}

Write-Host "Waiting up to $WaitTimeoutSeconds seconds for backend readiness ($healthUrl) and Flyway migrations..." -ForegroundColor Cyan
$deadline = (Get-Date).AddSeconds($WaitTimeoutSeconds)
$ready = $false
while ((Get-Date) -lt $deadline) {
    $status = Test-BackendEndpoint -Url $healthUrl
    $flywayOk = Test-FlywayApplied
    # /actuator/health is protected by SecurityConfig (returns 401 unauthenticated, 200 authenticated)
    if (($status -eq 200 -or $status -eq 401) -and $flywayOk) {
        $ready = $true
        break
    }
    Start-Sleep -Seconds 2
}

if (-not $ready) {
    Fail "Timed out waiting for Spring Boot backend at $healthUrl and Flyway V1-V5 migrations."
}
Write-Host 'Backend is up and Flyway migrations are applied.' -ForegroundColor Green

# 5. Seed accounts and resources
& $SeedScript -BackendUrl $BaseUrl
if ($LASTEXITCODE -ne 0) {
    Fail 'Demo data seeding failed.'
}

# 6. Verify all three accounts can authenticate & check expected roles
Write-Host 'Verifying authentication for all demo accounts...' -ForegroundColor Cyan
$expectedAccounts = @(
    @{ Email = 'pw.student@labslot.local'; Role = 'STUDENT' },
    @{ Email = 'pw.faculty@labslot.local'; Role = 'FACULTY' },
    @{ Email = 'pw.admin@labslot.local';   Role = 'ADMIN' }
)

$adminToken = $null
foreach ($acct in $expectedAccounts) {
    $loginRes = Invoke-JsonPost -Url "$BaseUrl/api/v1/auth/login" -Body @{
        email    = $acct.Email
        password = $demoPassword
    }
    if ($loginRes.StatusCode -ne 200 -or -not $loginRes.Body -or -not $loginRes.Body.accessToken) {
        Fail "Authentication verification failed for $($acct.Email) (HTTP $($loginRes.StatusCode))."
    }
    if ($loginRes.Body.user.role -cne $acct.Role) {
        Fail "Verified login for $($acct.Email), but role was '$($loginRes.Body.user.role)' instead of '$($acct.Role)'."
    }
    if ($acct.Role -eq 'ADMIN') {
        $adminToken = [string]$loginRes.Body.accessToken
    }
    Write-Host "  [AUTH OK] $($acct.Email) ($($acct.Role))" -ForegroundColor Green
}

function ConvertTo-JsonObject {
    param(
        [Parameter(Mandatory)]$Content,
        [Parameter(Mandatory)][string]$SourceName
    )

    $text = if ($Content -is [byte[]]) {
        [System.Text.Encoding]::UTF8.GetString($Content)
    }
    else {
        [string]$Content
    }

    if ([string]::IsNullOrWhiteSpace($text)) {
        Fail "Empty response body from $SourceName."
    }

    try {
        $parsed = $text | ConvertFrom-Json
    }
    catch {
        Fail "Invalid JSON response from ${SourceName}: $($_.Exception.Message)"
    }

    if ($null -eq $parsed -or $parsed -is [System.Array]) {
        Fail "Unexpected JSON structure from $SourceName (expected JSON object)."
    }

    return $parsed
}

# Verify authenticated actuator health
$authHealthResp = Invoke-WebRequest -Uri $healthUrl -Method 'GET' -Headers @{ Authorization = "Bearer $adminToken" } -UseBasicParsing -ErrorAction Stop
$healthBody = ConvertTo-JsonObject -Content $authHealthResp.Content -SourceName $healthUrl
if (-not $healthBody.PSObject.Properties['status']) {
    Fail "Actuator health response from $healthUrl is missing required 'status' property."
}
if ($healthBody.status -cne 'UP') {
    Fail "Actuator health status is '$($healthBody.status)', expected 'UP'."
}

# 7. Verify all expected resources exist and are ACTIVE
Write-Host 'Verifying seeded resources are ACTIVE...' -ForegroundColor Cyan
$requiredResources = @(
    'Computer Science Lab',
    'Projector - Seminar Hall',
    'Laptop Inventory',
    'Media Camera',
    'PW E2E Optics Lab'
)

$activeNames = @{}
$page = 0
do {
    $resourcesUrl = "$BaseUrl/api/v1/resources?page=$page&size=100&sort=id,asc"
    $resourcesResp = Invoke-WebRequest -Uri $resourcesUrl -Method 'GET' -Headers @{ Authorization = "Bearer $adminToken" } -UseBasicParsing -ErrorAction Stop
    $resourcesBody = ConvertTo-JsonObject -Content $resourcesResp.Content -SourceName $resourcesUrl

    if (-not $resourcesBody.PSObject.Properties['content']) {
        Fail "Resource list response from $resourcesUrl is missing required 'content' property."
    }
    if (-not $resourcesBody.PSObject.Properties['last']) {
        Fail "Resource list response from $resourcesUrl is missing required 'last' property."
    }

    foreach ($item in @($resourcesBody.content)) {
        if ($null -eq $item -or -not $item.PSObject.Properties['name'] -or -not $item.PSObject.Properties['status']) {
            Fail "Resource entry from $resourcesUrl is missing required 'name' or 'status' property."
        }
        if ($item.status -ceq 'ACTIVE') {
            $activeNames[[string]$item.name] = $item
        }
    }

    $isLast = [bool]$resourcesBody.last
    $page++
} while (-not $isLast)

foreach ($reqName in $requiredResources) {
    if (-not $activeNames.ContainsKey($reqName)) {
        Fail "Verification failed: expected ACTIVE resource '$reqName' was not found."
    }
}

# 8. Concise summary
Write-Host ''
Write-Host '====================================================================' -ForegroundColor Green
Write-Host ' LabSlot Demo Environment Ready' -ForegroundColor Green
Write-Host '====================================================================' -ForegroundColor Green
Write-Host "Backend URL   : $BaseUrl (health: $($healthBody.status))"
Write-Host 'Accounts      : pw.student@labslot.local (STUDENT), pw.faculty@labslot.local (FACULTY), pw.admin@labslot.local (ADMIN)'
Write-Host "Resources     : $($requiredResources.Count) ACTIVE demo resources verified"
Write-Host 'Next          : Ensure frontend is running (cd frontend; npm run dev) and run Playwright tests.'
exit 0
