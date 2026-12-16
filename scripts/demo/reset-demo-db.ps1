<#
.SYNOPSIS
    Safely resets the local LabSlot PostgreSQL schema for a clean faculty demo.

.DESCRIPTION
    Targets only the local Docker container 'labslot-postgres' and database 'labslot'.
    Drops and recreates the 'public' schema so Flyway can cleanly reapply V1-V5 migrations
    when Spring Boot starts. Preserves the PostgreSQL container and all Docker volumes.
#>
[CmdletBinding()]
param(
    [string]$ContainerName = 'labslot-postgres',
    [string]$DatabaseName = 'labslot',
    [string]$DatabaseUser = 'labslot_user'
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$ExpectedContainer = 'labslot-postgres'
$ExpectedDatabase = 'labslot'
$ExpectedUser = 'labslot_user'
$ConfirmationToken = 'RESET-LABSLOT-DEMO'

function Fail {
    param([string]$Message)
    Write-Error $Message
    exit 1
}

# 1. Refuse to run against any non-local or unexpected target
if ($ContainerName -cne $ExpectedContainer) {
    Fail "Refusing to run: ContainerName must be '$ExpectedContainer' (received '$ContainerName')."
}
if ($DatabaseName -cne $ExpectedDatabase) {
    Fail "Refusing to run: DatabaseName must be '$ExpectedDatabase' (received '$DatabaseName')."
}
if ($DatabaseUser -cne $ExpectedUser) {
    Fail "Refusing to run: DatabaseUser must be '$ExpectedUser' (received '$DatabaseUser')."
}

# 2. Verify Docker CLI and container state
if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
    Fail 'Docker CLI was not found on PATH. Start Docker Desktop and ensure docker is available.'
}

$runningState = & docker inspect --format '{{.State.Running}}' $ExpectedContainer 2>$null
if ($LASTEXITCODE -ne 0) {
    Fail "Docker container '$ExpectedContainer' does not exist. Start local infrastructure with 'docker compose up -d' first."
}
if ($runningState.Trim() -ne 'true') {
    Fail "Docker container '$ExpectedContainer' is not running (state: '$($runningState.Trim())'). Start it with 'docker compose up -d'."
}

# 3. Verify the container's configured database is exactly 'labslot'
$containerDb = & docker exec $ExpectedContainer printenv POSTGRES_DB 2>$null
if ($LASTEXITCODE -ne 0 -or $containerDb.Trim() -cne $ExpectedDatabase) {
    Fail "Refusing to run: container '$ExpectedContainer' POSTGRES_DB is '$($containerDb.Trim())', expected '$ExpectedDatabase'."
}

# 4. Print clear warning and require explicit confirmation
Write-Host ''
Write-Host '====================================================================' -ForegroundColor Yellow
Write-Host ' WARNING: DESTRUCTIVE LOCAL DATABASE RESET' -ForegroundColor Yellow
Write-Host '====================================================================' -ForegroundColor Yellow
Write-Host "Target container : $ExpectedContainer"
Write-Host "Target database  : $ExpectedDatabase (user: $ExpectedUser)"
Write-Host 'Action           : DROP SCHEMA public CASCADE; CREATE SCHEMA public;'
Write-Host 'Data cleared     : users, resources, bookings, idempotency_records, flyway_schema_history'
Write-Host 'Preserved        : Docker containers, postgres_data volume, rabbitmq_data volume, migration files'
Write-Host ''

$typed = Read-Host "Type $ConfirmationToken to proceed"
if ($typed -cne $ConfirmationToken) {
    Fail "Confirmation did not match '$ConfirmationToken'. Aborting without changes."
}

# 5. Reset the public schema inside labslot
Write-Host "Resetting 'public' schema in '$ExpectedDatabase'..." -ForegroundColor Cyan

$resetSql = @"
DROP SCHEMA public CASCADE;
CREATE SCHEMA public AUTHORIZATION $ExpectedUser;
GRANT ALL ON SCHEMA public TO $ExpectedUser;
"@

$resetSql | & docker exec -i $ExpectedContainer psql -v ON_ERROR_STOP=1 -U $ExpectedUser -d $ExpectedDatabase
if ($LASTEXITCODE -ne 0) {
    Fail "PostgreSQL schema reset failed with exit code $LASTEXITCODE."
}

Write-Host "Schema reset complete for '$ExpectedDatabase' in '$ExpectedContainer'." -ForegroundColor Green
Write-Host 'Next: Start (or restart) the Spring Boot backend so Flyway applies V1-V5 migrations.' -ForegroundColor Cyan
exit 0
