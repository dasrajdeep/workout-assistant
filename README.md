# MyWorkout — Home Calisthenics Coach

MyWorkout is a multi-platform home calisthenics coaching, workout tracking, and heart-rate analytics suite consisting of an **Android app**, a **FastAPI backend** running on Google Cloud Run + Cloud Firestore, and a **React/Vite web dashboard**.

## Repository Structure

```text
MyWorkout/
├── app/                     # Android app (Kotlin, Jetpack Compose, BLE HRM, Firebase)
├── service/                 # FastAPI sync & AI analytics backend (Cloud Run + Firestore)
├── ui/                      # React 19 + TypeScript + Vite web dashboard (Cloud Run + Nginx)
├── cloud.config.example.env # Template for local gitignored cloud.config.env
├── deploy-all.ps1           # Deploy both backend API and web dashboard to Google Cloud Run
├── build.gradle.kts         # Root Gradle configuration
└── gradle/                  # Version catalog (libs.versions.toml)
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

## Cloud Configuration

All environment-specific Google Cloud, Firestore, OAuth, and endpoint settings live in a single gitignored file at the repository root: `cloud.config.env`.

1. Copy `cloud.config.example.env` to `cloud.config.env`:
   ```bash
   cp cloud.config.example.env cloud.config.env
   ```
2. Fill in your GCP project ID, region, Firestore database ID, Cloud Run service names, API URL, Google OAuth Web Client ID, allowed user emails, and CORS origins.

Gradle (`app/`), Vite (`ui/`), Docker Compose (`service/`), and all Cloud Run deployment scripts read from `cloud.config.env` automatically.

## Local Development

### 1. Backend Service (`service/`)

The local Compose stack runs the FastAPI service alongside the **Firestore Emulator** using settings from `cloud.config.env`:

1. Create `cloud.config.env` from `cloud.config.example.env`.
2. Create `service/llm.json` from `service/llm.example.json` with your OpenAI API key for local analytics testing.
3. Start the stack:
   ```bash
   cd service
   docker compose up -d --build
   ```
4. The API is available at `http://localhost:8000` (Swagger UI at `http://localhost:8000/docs`, health check at `http://localhost:8000/health`), and the Firestore emulator listens on port `8085`.

### 2. Web Dashboard (`ui/`)

1. Vite automatically falls back to `cloud.config.env`. To target a local backend instead, copy `ui/.env.example` to `ui/.env.local` and set `VITE_API_BASE_URL=http://localhost:8000`.
2. Install dependencies and launch the Vite dev server:
   ```bash
   cd ui
   npm install
   npm run dev
   ```
3. Make sure your local origin (e.g., `http://localhost:5173`) is listed under **Authorized JavaScript origins** in Google Cloud Console for your OAuth Web Client ID.

### 3. Android App (`app/`)

1. Ensure `cloud.config.env` is configured at the repository root (Gradle injects `GOOGLE_CLIENT_ID` and `API_BASE_URL` into `BuildConfig`) and `app/google-services.json` is present for the Firebase / Google Services Gradle plugin.
2. Open the repository root in Android Studio, or build from the command line:
   ```bash
   ./gradlew assembleDebug
   ```
3. In the app settings, you can toggle between the configured production backend and a local debug server (`http://127.0.0.1:8000` via `adb reverse`).

## Deployment (Google Cloud Run)

Deploy both the backend API and web dashboard to Google Cloud Run using the settings in `cloud.config.env`:

```powershell
./deploy-all.ps1
```

Or deploy each service independently:
- **Backend**: `service/deploy.ps1` (Windows) or `service/deploy.sh` (Bash) — enables required GCP APIs, initializes Firestore, configures IAM bindings, generates runtime environment variables from `cloud.config.env`, and binds `OPENAI_API_KEY` from Secret Manager (`OPENAI_SECRET_NAME`).
- **Web UI**: `ui/deploy.ps1` (Windows) or `ui/deploy.sh` (Bash) — builds production assets with Vite using `cloud.config.env` and deploys the Nginx container to Cloud Run.
