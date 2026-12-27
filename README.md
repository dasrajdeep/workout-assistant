# MyWorkout — Home Calisthenics Coach

MyWorkout is a multi-platform home calisthenics coaching, workout tracking, and heart-rate analytics suite consisting of an **Android app**, a **FastAPI backend** running on Google Cloud Run + Cloud Firestore, and a **React/Vite web dashboard**.

## Repository Structure

```text
MyWorkout/
├── app/                # Android app (Kotlin, Jetpack Compose, BLE HRM, Firebase)
├── service/            # FastAPI sync & AI analytics backend (Cloud Run + Firestore)
├── ui/                 # React 19 + TypeScript + Vite web dashboard (Cloud Run + Nginx)
├── deploy-all.ps1      # Deploy both backend API and web dashboard to Google Cloud Run
├── build.gradle.kts    # Root Gradle configuration
└── gradle/             # Version catalog (libs.versions.toml)
```

## Key Features

- **Android App (`app/`)**
  - Built with Kotlin, Jetpack Compose, and Material 3 (`com.fiber.myworkout`, minSdk 24 / targetSdk 34).
  - AI-assisted workout plan generation, exercise guides, and coaching via OpenAI.
  - Real-time **Garmin BLE Heart Rate Monitor (HRM)** connectivity and training session recording.
  - Google Sign-In authentication, Google Drive backup, and bidirectional sync with the Cloud Run backend.
  - Firebase Analytics, Firebase App Distribution, and automatic versioning derived from Git commit count (`1.0.<commit-count>`).
- **Backend API (`service/`)**
  - FastAPI service backed by **Google Cloud Firestore** (`users/{email}/...`).
  - Google OAuth ID token verification with configurable email whitelist (`ALLOWED_USERS`).
  - OpenAI-powered analytics agent (`analytics_agent.py`) for answering natural-language training questions and analyzing individual workout sessions.
  - One-time migration utilities for moving legacy PostgreSQL / Cloud SQL data into Firestore.
- **Web Dashboard (`ui/`)**
  - React 19 + TypeScript + Vite + Recharts single-page application served via Nginx on Cloud Run.
  - Google Identity Services sign-in.
  - Interactive workout plan view, muscle group taxonomy breakdown, Garmin HRM session charts, and AI coaching insights.

## Backend API Endpoints

All `/api/*` routes require a valid Google OAuth ID token in `Authorization: Bearer <token>` from a whitelisted account.

| Method | Path | Description |
| --- | --- | --- |
| `GET` | `/health` | Unauthenticated health check for Cloud Run |
| `GET` | `/api/auth/me` | Returns the authenticated user's profile |
| `POST` | `/api/sync` | Bidirectional sync for workout plans, equipment settings, and HRM sessions |
| `GET` | `/api/state` | Fetches the user's saved workout plan and equipment configuration |
| `GET` | `/api/sessions` | Lists recorded training sessions with heart-rate telemetry |
| `POST` | `/api/analytics` | Runs the AI analytics agent over the user's workout and session data |
| `POST` | `/api/analytics/session` | Generates a detailed AI analysis for a specific training session |

## Local Development

### 1. Backend Service (`service/`)

The local Compose stack runs the FastAPI service alongside the **Firestore Emulator**:

1. Create `service/llm.json` from `service/llm.example.json` with your OpenAI API key for local analytics testing.
2. Start the stack:
   ```bash
   cd service
   docker compose up -d --build
   ```
3. The API is available at `http://localhost:8000` (Swagger UI at `http://localhost:8000/docs`, health check at `http://localhost:8000/health`), and the Firestore emulator listens on port `8085`.

### 2. Web Dashboard (`ui/`)

1. Configure local environment variables by copying `ui/.env.example` to `ui/.env.local` and setting `VITE_GOOGLE_CLIENT_ID` (and `VITE_API_BASE_URL` if targeting a local backend).
2. Install dependencies and launch the Vite dev server:
   ```bash
   cd ui
   npm install
   npm run dev
   ```
3. Make sure your local origin (e.g., `http://localhost:5173`) is listed under **Authorized JavaScript origins** in Google Cloud Console for your OAuth Web Client ID.

### 3. Android App (`app/`)

1. Open the repository root in Android Studio, or build from the command line:
   ```bash
   ./gradlew assembleDebug
   ```
2. Ensure `app/google-services.json` is present for the Firebase / Google Services Gradle plugin.
3. In the app settings, you can toggle between the Cloud Run production backend and a local debug server (`http://127.0.0.1:8000` via `adb reverse`).

## Deployment (Google Cloud Run)

Deploy both the backend API (`myworkout-api`) and web dashboard (`myworkout-ui`) to Google Cloud Run (`us-west1`):

```powershell
./deploy-all.ps1
```

Or deploy each service independently:
- **Backend**: `service/deploy.ps1` (Windows) or `service/deploy.sh` (Bash) — configures required GCP APIs, Firestore, IAM bindings, environment variables from `service/env.yaml`, and binds `OPENAI_API_KEY` from Secret Manager (`your-openai-secret-name:latest`).
- **Web UI**: `ui/deploy.ps1` (Windows) or `ui/deploy.sh` (Bash) — builds production assets with Vite and deploys the Nginx container to Cloud Run.

### Migrating Legacy PostgreSQL Data to Firestore

If migrating existing data from Cloud SQL / PostgreSQL into Firestore, see:
- `service/migrate_database.ps1` and `service/migrate_sql_to_firestore.py` (live SQL connection)
- `service/migrate_sql_dump_to_firestore.py` (direct import from a PostgreSQL `.sql` dump)
