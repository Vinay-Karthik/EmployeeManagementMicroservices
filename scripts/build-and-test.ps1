param(
    [switch]$SkipPackage
)

$ErrorActionPreference = "Stop"

$services = @(
    "discovery-server",
    "auth-service",
    "employee-service",
    "attendance-service",
    "leave-service",
    "payroll-service",
    "notification-service",
    "api-gateway"
)

$root = Split-Path -Parent $PSScriptRoot
$goal = if ($SkipPackage) { "test" } else { "package" }

foreach ($svc in $services) {
    Write-Host "`n=== Building & Testing $svc ($goal) ===" -ForegroundColor Cyan
    Push-Location (Join-Path $root $svc)
    try {
        & .\mvnw.cmd clean $goal
        if ($LASTEXITCODE -ne 0) {
            throw "Build failed for $svc with exit code $LASTEXITCODE"
        }
    }
    finally {
        Pop-Location
    }
}

Write-Host "`nAll 8 microservices passed ($goal)!" -ForegroundColor Green
