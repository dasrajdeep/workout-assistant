# PowerShell script to deploy the backend FastAPI service to Google Cloud Run with Firestore
# Reads configuration from the gitignored cloud.config.env file at the repository root.
$ErrorActionPreference = "Stop"

$ServiceDir = $PSScriptRoot
$RootDir = Split-Path $ServiceDir -Parent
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
$ServiceName = Get-RequiredConfig "CLOUD_RUN_API_SERVICE"
$FirestoreDatabase = Get-RequiredConfig "FIRESTORE_DATABASE"
$OpenAiSecretName = Get-RequiredConfig "OPENAI_SECRET_NAME"
$AllowedUsers = Get-RequiredConfig "ALLOWED_USERS"
$GoogleClientIds = if ($Config.ContainsKey("GOOGLE_CLIENT_IDS") -and $Config["GOOGLE_CLIENT_IDS"]) { $Config["GOOGLE_CLIENT_IDS"] } else { Get-RequiredConfig "GOOGLE_CLIENT_ID" }
$AllowedOrigins = if ($Config.ContainsKey("ALLOWED_ORIGINS") -and $Config["ALLOWED_ORIGINS"]) { $Config["ALLOWED_ORIGINS"] } else { "*" }

$ProjectNumber = if ($Config.ContainsKey("GCP_PROJECT_NUMBER") -and $Config["GCP_PROJECT_NUMBER"]) {
    $Config["GCP_PROJECT_NUMBER"]
} else {
    (& $GcloudCmd projects describe $ProjectId --format="value(projectNumber)").Trim()
}
$ComputeServiceAccount = "$ProjectNumber-compute@developer.gserviceaccount.com"

Write-Host "=== Step 1: Setting active Google Cloud Project to $ProjectId ===" -ForegroundColor Cyan
& $GcloudCmd config set project $ProjectId --quiet
& $GcloudCmd config set run/region $Region --quiet

Write-Host "=== Step 2: Enabling required Google Cloud APIs ===" -ForegroundColor Cyan
& $GcloudCmd services enable `
    run.googleapis.com `
    firestore.googleapis.com `
    artifactregistry.googleapis.com `
    cloudbuild.googleapis.com `
    secretmanager.googleapis.com `
    --quiet

Write-Host "=== Step 3: Checking / Initializing Cloud Firestore (Native Mode) ===" -ForegroundColor Cyan
try {
    & $GcloudCmd firestore databases create --database=$FirestoreDatabase --location=$Region --type=firestore-native --project=$ProjectId --quiet 2>$null
    Write-Host "Firestore database created in $Region." -ForegroundColor Green
} catch {
    Write-Host "Firestore database already exists or is initialized." -ForegroundColor Yellow
}

Write-Host "=== Step 4: Granting IAM Roles to Cloud Run Service Account ($ComputeServiceAccount) ===" -ForegroundColor Cyan
& $GcloudCmd projects add-iam-policy-binding $ProjectId `
    --member="serviceAccount:$ComputeServiceAccount" `
    --role="roles/datastore.user" `
    --quiet

try {
    & $GcloudCmd secrets add-iam-policy-binding $OpenAiSecretName `
        --project=$ProjectId `
        --member="serviceAccount:$ComputeServiceAccount" `
        --role="roles/secretmanager.secretAccessor" `
        --quiet
} catch {
    Write-Host "Warning: Could not bind secret accessor for $OpenAiSecretName." -ForegroundColor Yellow
}

Write-Host "=== Step 5: Deploying $ServiceName to Cloud Run ===" -ForegroundColor Cyan
Set-Location $ServiceDir

function Format-YamlString([string]$Value) {
    $escaped = $Value.Replace('\', '\\').Replace('"', '\"')
    return "`"$escaped`""
}

$TempEnvYaml = Join-Path $ServiceDir ".env.deploy.yaml"
@(
    "ALLOWED_USERS: $(Format-YamlString $AllowedUsers)"
    "GOOGLE_CLIENT_IDS: $(Format-YamlString $GoogleClientIds)"
    "GOOGLE_CLOUD_PROJECT: $(Format-YamlString $ProjectId)"
    "FIRESTORE_DATABASE: $(Format-YamlString $FirestoreDatabase)"
    "ALLOWED_ORIGINS: $(Format-YamlString $AllowedOrigins)"
) | Set-Content -Path $TempEnvYaml -Encoding UTF8

try {
    & $GcloudCmd run deploy $ServiceName `
        --project $ProjectId `
        --source . `
        --region $Region `
        --platform managed `
        --allow-unauthenticated `
        --min-instances 0 `
        --max-instances 2 `
        --memory 512Mi `
        --cpu 1 `
        --timeout 120 `
        --env-vars-file $TempEnvYaml `
        --set-secrets "OPENAI_API_KEY=${OpenAiSecretName}:latest" `
        --quiet
} finally {
    if (Test-Path $TempEnvYaml) {
        Remove-Item $TempEnvYaml -Force
    }
}

Write-Host "=== Backend Deployment Complete ===" -ForegroundColor Green
$ServiceUrl = (& $GcloudCmd run services describe $ServiceName --project $ProjectId --region $Region --format="value(status.url)")
Write-Host "Live Backend URL: $ServiceUrl" -ForegroundColor Cyan
Write-Host "Health Check: $ServiceUrl/health" -ForegroundColor Cyan
