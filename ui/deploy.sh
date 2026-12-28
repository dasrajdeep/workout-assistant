#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
CONFIG_FILE="$ROOT_DIR/cloud.config.env"

if [[ ! -f "$CONFIG_FILE" ]]; then
  echo "Error: Missing cloud config file at '$CONFIG_FILE'." >&2
  echo "Copy cloud.config.example.env to cloud.config.env and fill in your values." >&2
  exit 1
fi

set -a
# shellcheck source=/dev/null
source "$CONFIG_FILE"
set +a

: "${GOOGLE_CLOUD_PROJECT:?GOOGLE_CLOUD_PROJECT is required in cloud.config.env}"
: "${GCP_REGION:?GCP_REGION is required in cloud.config.env}"
: "${CLOUD_RUN_UI_SERVICE:?CLOUD_RUN_UI_SERVICE is required in cloud.config.env}"
: "${API_BASE_URL:?API_BASE_URL is required in cloud.config.env}"
: "${GOOGLE_CLIENT_ID:?GOOGLE_CLIENT_ID is required in cloud.config.env}"

PROD_ENV="$SCRIPT_DIR/.env.production.local"
trap 'rm -f "$PROD_ENV"' EXIT

cat > "$PROD_ENV" <<EOF
VITE_API_BASE_URL=$API_BASE_URL
VITE_GOOGLE_CLIENT_ID=$GOOGLE_CLIENT_ID
EOF

echo "Deploying Web Dashboard to Google Cloud Run ($CLOUD_RUN_UI_SERVICE in $GCP_REGION)..."

cd "$SCRIPT_DIR"
gcloud run deploy "$CLOUD_RUN_UI_SERVICE" \
  --project "$GOOGLE_CLOUD_PROJECT" \
  --source . \
  --region "$GCP_REGION" \
  --platform managed \
  --allow-unauthenticated

echo "Deployment finished successfully."
