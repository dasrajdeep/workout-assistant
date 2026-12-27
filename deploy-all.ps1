# PowerShell script to deploy both backend and web dashboard to Google Cloud Run
$ErrorActionPreference = "Stop"

Write-Host "==========================================" -ForegroundColor Magenta
Write-Host "   Deploying MyWorkout to Google Cloud Run" -ForegroundColor Magenta
Write-Host "==========================================" -ForegroundColor Magenta

$RootDir = $PSScriptRoot

# 1. Deploy Backend API
Write-Host "`n>>> [1/2] Deploying Backend API..." -ForegroundColor Cyan
& "$RootDir\service\deploy.ps1"

# 2. Deploy Web Dashboard
Write-Host "`n>>> [2/2] Deploying Web UI Dashboard..." -ForegroundColor Cyan
& "$RootDir\ui\deploy.ps1"

Write-Host "`n==========================================" -ForegroundColor Green
Write-Host "   All Services Deployed to Cloud Run!" -ForegroundColor Green
Write-Host "==========================================" -ForegroundColor Green
