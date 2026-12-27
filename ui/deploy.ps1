# PowerShell script to deploy the React web dashboard to Google Cloud Run
$ErrorActionPreference = "Stop"

$GcloudCmd = "C:\path\to\google-cloud-sdk\bin\gcloud.cmd"
if (Test-Path $GcloudCmd) {
    $GcloudBinDir = Split-Path $GcloudCmd -Parent
    if ($env:PATH -notlike "*$GcloudBinDir*") {
        $env:PATH = "$GcloudBinDir;$env:PATH"
    }
}

$ProjectId = "your-gcp-project-id"
$Region = "us-west1"
$ServiceName = "myworkout-ui"

Write-Host "=== Step 1: Setting active Google Cloud Project to $ProjectId ===" -ForegroundColor Cyan
& $GcloudCmd config set project $ProjectId
& $GcloudCmd config set run/region $Region

Write-Host "=== Step 2: Building production web assets (Vite) ===" -ForegroundColor Cyan
$UiDir = $PSScriptRoot
Set-Location $UiDir

npm run build

Write-Host "=== Step 3: Deploying $ServiceName container to Cloud Run ===" -ForegroundColor Cyan
& $GcloudCmd run deploy $ServiceName `
    --project $ProjectId `
    --source . `
    --region $Region `
    --platform managed `
    --allow-unauthenticated `
    --min-instances 0 `
    --max-instances 2 `
    --memory 256Mi `
    --cpu 1

Write-Host "=== Web Dashboard Deployment Complete ===" -ForegroundColor Green
$UiUrl = (& $GcloudCmd run services describe $ServiceName --project $ProjectId --region $Region --format="value(status.url)")
Write-Host "Live Web Dashboard URL: $UiUrl" -ForegroundColor Cyan
