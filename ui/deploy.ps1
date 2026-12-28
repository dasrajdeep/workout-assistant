# PowerShell script to deploy the React web dashboard to Google Cloud Run
# Reads configuration from the gitignored cloud.config.env file at the repository root.
$ErrorActionPreference = "Stop"

$UiDir = $PSScriptRoot
$RootDir = Split-Path $UiDir -Parent
$ConfigPath = Join-Path $RootDir "cloud.config.env"

if (-not (Test-Path $ConfigPath)) {
    throw "Missing cloud config file at '$ConfigPath'. Copy cloud.config.example.env to cloud.config.env and fill in your values."
}

$Config = @{}
foreach ($rawLine in Get-Content $ConfigPath) {
    $line = $rawLine.Trim()
    if (-not $line -or $line.StartsWith("#")) { continue }
    $idx = $line.IndexOf("=")
    if ($idx -le 0) { continue }
    $key = $line.Substring(0, $idx).Trim()
    $val = $line.Substring($idx + 1).Trim()
    if (($val.StartsWith('"') -and $val.EndsWith('"')) -or ($val.StartsWith("'") -and $val.EndsWith("'"))) {
        $val = $val.Substring(1, $val.Length - 2)
    }
    $Config[$key] = $val
}

function Get-RequiredConfig([string]$Key) {
    if (-not $Config.ContainsKey($Key) -or [string]::IsNullOrWhiteSpace($Config[$Key])) {
        throw "Required setting '$Key' is missing in '$ConfigPath'."
    }
    return $Config[$Key]
}

function Resolve-Gcloud {
    if ($Config.ContainsKey("GCLOUD_BIN") -and (Test-Path $Config["GCLOUD_BIN"])) {
        return $Config["GCLOUD_BIN"]
    }
    $cmd = Get-Command gcloud -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    $defaultWinPath = Join-Path $env:LOCALAPPDATA "Google\Cloud SDK\google-cloud-sdk\bin\gcloud.cmd"
    if (Test-Path $defaultWinPath) { return $defaultWinPath }
    throw "Could not find 'gcloud'. Install Google Cloud SDK, add it to PATH, or set GCLOUD_BIN in cloud.config.env."
}

$GcloudCmd = Resolve-Gcloud
$GcloudBinDir = Split-Path $GcloudCmd -Parent
if ($GcloudBinDir -and ($env:PATH -notlike "*$GcloudBinDir*")) {
    $env:PATH = "$GcloudBinDir;$env:PATH"
}

$ProjectId = Get-RequiredConfig "GOOGLE_CLOUD_PROJECT"
$Region = Get-RequiredConfig "GCP_REGION"
$ServiceName = Get-RequiredConfig "CLOUD_RUN_UI_SERVICE"
$ApiBaseUrl = Get-RequiredConfig "API_BASE_URL"
$GoogleClientId = Get-RequiredConfig "GOOGLE_CLIENT_ID"

Write-Host "=== Step 1: Setting active Google Cloud Project to $ProjectId ===" -ForegroundColor Cyan
& $GcloudCmd config set project $ProjectId
& $GcloudCmd config set run/region $Region

Set-Location $UiDir

$TempProdEnv = Join-Path $UiDir ".env.production.local"
@(
    "VITE_API_BASE_URL=$ApiBaseUrl"
    "VITE_GOOGLE_CLIENT_ID=$GoogleClientId"
) | Set-Content -Path $TempProdEnv -Encoding UTF8

try {
    Write-Host "=== Step 2: Building production web assets (Vite) ===" -ForegroundColor Cyan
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
} finally {
    if (Test-Path $TempProdEnv) {
        Remove-Item $TempProdEnv -Force
    }
}

Write-Host "=== Web Dashboard Deployment Complete ===" -ForegroundColor Green
$UiUrl = (& $GcloudCmd run services describe $ServiceName --project $ProjectId --region $Region --format="value(status.url)")
Write-Host "Live Web Dashboard URL: $UiUrl" -ForegroundColor Cyan
