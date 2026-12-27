#!/usr/bin/env bash
set -e

PROJECT_ID="your-gcp-project-id"
REGION="us-west1"
SERVICE_NAME="myworkout-ui"

echo "Deploying Web Dashboard to Google Cloud Run ($SERVICE_NAME in $REGION)..."

gcloud run deploy "$SERVICE_NAME" \
  --project "$PROJECT_ID" \
  --source . \
  --region "$REGION" \
  --platform managed \
  --allow-unauthenticated

echo "Deployment finished successfully."
