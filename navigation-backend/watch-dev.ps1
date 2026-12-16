# Backend dev mode with auto-restart on save.
#
# How it works: polls src/main every second for the newest file-write timestamp. On change, it
# kills the running "mvn spring-boot:run" process TREE (taskkill /T /F -- Stop-Process alone only
# kills the top-level mvn.cmd wrapper and leaves the forked Spring Boot JVM child running, which
# then keeps port 8085 held) and starts a fresh one. This is a full restart (~15-20s), not an
# in-place hot-swap: spring-boot-devtools' own restart classloader was tried first, but its
# shutdown/rebind race is flaky under Maven's forked-process mode on Windows (the old Tomcat
# socket isn't always released before the new one tries to bind) -- a full restart is slower but
# reliable, which matters more for a "just works" dev loop.
#
# Same JDK 21 + Docker-Postgres env vars as run-dev.ps1 (this script supersedes it for day-to-day
# dev -- use run-dev.ps1 directly only for one-off "mvn verify"-style commands).
#
# NOTE: the Docker backend container also binds host port 8085 -- stop it first
# (docker compose stop backend, from infra/) or the first start will fail with a port conflict.
#
# Usage: ./watch-dev.ps1
# If PowerShell blocks the script, run once: powershell -ExecutionPolicy Bypass -File .\watch-dev.ps1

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

$srcPath = Join-Path $PSScriptRoot "src\main"

function Get-LatestWriteTime {
    $latest = Get-ChildItem -Path $srcPath -Recurse -File |
        Measure-Object -Property LastWriteTimeUtc -Maximum
    return $latest.Maximum
}

Write-Host "[watch-dev] Watching $srcPath -- saves restart the backend automatically." -ForegroundColor Cyan

while ($true) {
    $lastChange = Get-LatestWriteTime
    Write-Host "`n[watch-dev] Starting backend..." -ForegroundColor Green
    $proc = Start-Process -FilePath "mvn.cmd" -ArgumentList "spring-boot:run" -NoNewWindow -PassThru

    $restarting = $false
    while (-not $proc.HasExited) {
        Start-Sleep -Seconds 1
        $current = Get-LatestWriteTime
        if ($current -gt $lastChange) {
            Write-Host "[watch-dev] Change detected -- restarting backend..." -ForegroundColor Yellow
            taskkill /PID $proc.Id /T /F *> $null
            Start-Sleep -Seconds 2   # let Windows fully release the port before rebinding
            $restarting = $true
            break
        }
    }

    if (-not $restarting) {
        Write-Host "[watch-dev] Backend process exited on its own (exit code $($proc.ExitCode)). Stopping watcher." -ForegroundColor Red
        break
    }
}
