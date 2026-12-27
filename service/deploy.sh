#!/usr/bin/env bash
set -e

PROJECT_ID="your-gcp-project-id"
REGION="us-west1"
SERVICE_NAME="myworkout-api"

echo "Deploying backend API to Google Cloud Run ($SERVICE_NAME in $REGION)..."

gcloud run deploy "$SERVICE_NAME" \
  --project "$PROJECT_ID" \
  --source . \
  --region "$REGION" \
  --platform managed \
  --allow-unauthenticated \
  --env-vars-file env.yaml \
  --set-secrets OPENAI_API_KEY=your-openai-secret-name:latest

echo "Deployment finished successfully."
