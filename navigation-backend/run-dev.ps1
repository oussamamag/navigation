# Runs the Navigation backend under JDK 21, against the Docker Postgres (infra/docker-compose.yml).
#
# Why: this machine's default JAVA_HOME isn't JDK 21 (Spring Boot 3.3 / Mockito need it), and
# there's no local Postgres on 5432 -- only the Docker one, published on :5442. This script sets
# both without touching your global environment, so "mvn spring-boot:run" just works no matter
# which terminal you run it from.
#
# NOTE: the Docker backend container also binds host port 8085 -- stop it first
# (docker compose stop backend, from infra/) or this will fail with a port-already-in-use error.
#
# Usage:
#   ./run-dev.ps1                 # -> mvn spring-boot:run  (backend on http://localhost:8085)
#   ./run-dev.ps1 verify          # -> mvn verify
#   ./run-dev.ps1 clean package   # -> mvn clean package
#
# If PowerShell blocks the script, run once: powershell -ExecutionPolicy Bypass -File .\run-dev.ps1

$jdk21 = "C:\Program Files\Eclipse Adoptium\jdk-21.0.12.101-hotspot"
if (-not (Test-Path $jdk21)) {
    Write-Error "JDK 21 not found at $jdk21 -- edit this script to point at your JDK 21 install."
    exit 1
}
$env:JAVA_HOME = $jdk21
$env:PATH = "$jdk21\bin;$env:PATH"
Write-Host "JAVA_HOME = $env:JAVA_HOME" -ForegroundColor Cyan

$env:NAVIGATION_DB_URL = "jdbc:postgresql://localhost:5442/navigation"
$env:NAVIGATION_DB_USER = "navigation"
$env:NAVIGATION_DB_PASSWORD = "navigation"
Write-Host "NAVIGATION_DB_URL = $env:NAVIGATION_DB_URL" -ForegroundColor Cyan
Write-Host "(targets the Docker Postgres -- run: docker compose up -d postgres, from infra/, first)" -ForegroundColor DarkGray

if ($args.Count -eq 0) {
    mvn spring-boot:run
} else {
    mvn @args
}
