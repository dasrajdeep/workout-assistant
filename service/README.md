# Home Calisthenics Coach - Sync Service

FastAPI service with PostgreSQL persistence designed to run in Docker.

## Features
- **Bidirectional Sync (`POST /api/sync`)**: Ingests and synchronizes workout routines, exercise completion states, equipment settings, and training frequency with conflict resolution.
- **Garmin HRM Telemetry Ingestion**: Saves training sessions along with duration, sample count, and heart rate telemetry (Average BPM, Peak BPM, Min BPM).
- **Session History (`GET /api/sessions`)**: Provides historical training telemetry for analytics.
- **Relational SQL Schema**: Backed by PostgreSQL (or SQLite for local development).

## Running with Docker Compose (Recommended)

From the `service/` directory:

```bash
docker compose up -d --build
```

This will launch:
1. **`calisthenics_sync_service`**: FastAPI running on port `8000`.
2. **`calisthenics_postgres_db`**: PostgreSQL 16 database running on port `5432` with a persistent Docker volume (`postgres_data`).

### Interactive API Documentation
Once running, browse to:
- Swagger UI: `http://localhost:8000/docs`
- ReDoc: `http://localhost:8000/redoc`
- Health check: `http://localhost:8000/health`

## Web Dashboard Google Sign-In

The dashboard uses Google Identity Services and the API verifies Google ID tokens before returning `/api/state` or `/api/sessions`. Configure the same OAuth Web client ID in both the UI and service:

- UI: copy `ui/.env.example` to `ui/.env.local` and set `VITE_GOOGLE_CLIENT_ID`.
- Service: set `GOOGLE_CLIENT_ID` in the environment used by Docker Compose.
- Google Cloud Console: add each exact dashboard origin under **Authorized JavaScript origins** (for local Vite, `http://localhost:5173`). Origins must match the browser URL, including scheme and port.

The downloaded OAuth client-secret JSON is not needed by the browser; keep it out of version control. The browser uses only the public client ID. The current `/api/sync` route remains the mobile sync endpoint and is not protected by this web sign-in flow.

Authenticated dashboard data is partitioned by the verified Google account email. Before deploying this schema change to an existing PostgreSQL database, apply `migrations/001_email_user_ids_postgresql.sql`; `Base.metadata.create_all()` does not alter existing column widths. New plan IDs use `plan_<email>`, so records previously stored under a Google subject or another user ID are not automatically reassigned.
