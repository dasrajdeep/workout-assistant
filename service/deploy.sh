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
: "${CLOUD_RUN_API_SERVICE:?CLOUD_RUN_API_SERVICE is required in cloud.config.env}"
: "${FIRESTORE_DATABASE:?FIRESTORE_DATABASE is required in cloud.config.env}"
: "${OPENAI_SECRET_NAME:?OPENAI_SECRET_NAME is required in cloud.config.env}"
: "${ALLOWED_USERS:?ALLOWED_USERS is required in cloud.config.env}"

GOOGLE_CLIENT_IDS="${GOOGLE_CLIENT_IDS:-${GOOGLE_CLIENT_ID:-}}"
: "${GOOGLE_CLIENT_IDS:?GOOGLE_CLIENT_IDS or GOOGLE_CLIENT_ID is required in cloud.config.env}"
ALLOWED_ORIGINS="${ALLOWED_ORIGINS:-*}"

ENV_YAML="$SCRIPT_DIR/.env.deploy.yaml"
trap 'rm -f "$ENV_YAML"' EXIT

yaml_quote() {
  local val="$1"
  val="${val//\\/\\\\}"
  val="${val//\"/\\\"}"
  printf '"%s"' "$val"
}

cat > "$ENV_YAML" <<EOF
ALLOWED_USERS: $(yaml_quote "$ALLOWED_USERS")
GOOGLE_CLIENT_IDS: $(yaml_quote "$GOOGLE_CLIENT_IDS")
GOOGLE_CLOUD_PROJECT: $(yaml_quote "$GOOGLE_CLOUD_PROJECT")
FIRESTORE_DATABASE: $(yaml_quote "$FIRESTORE_DATABASE")
ALLOWED_ORIGINS: $(yaml_quote "$ALLOWED_ORIGINS")
EOF

echo "Deploying backend API to Google Cloud Run ($CLOUD_RUN_API_SERVICE in $GCP_REGION)..."

cd "$SCRIPT_DIR"
gcloud run deploy "$CLOUD_RUN_API_SERVICE" \
  --project "$GOOGLE_CLOUD_PROJECT" \
  --source . \
  --region "$GCP_REGION" \
  --platform managed \
  --allow-unauthenticated \
  --env-vars-file "$ENV_YAML" \
  --set-secrets "OPENAI_API_KEY=${OPENAI_SECRET_NAME}:latest"

echo "Deployment finished successfully."
