import os
import time
from typing import List, Optional
from fastapi import FastAPI, Depends, HTTPException, status
from fastapi.middleware.cors import CORSMiddleware
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from google.auth.transport.requests import Request as GoogleRequest
from google.oauth2 import id_token as google_id_token

import analytics_agent
import firestore_db
from schemas import (
    AnalyticsRequest,
    AnalyticsResponseDto,
    SessionAnalysisRequest,
    SessionAnalysisResponseDto,
    SyncPayloadDto,
    SyncResponseDto,
    WorkoutPlanDto,
    WorkoutDayDto,
    ExerciseItemDto,
    EquipmentConfigDto,
    TrainingSessionDto
)

app = FastAPI(
    title="Home Calisthenics Coach Sync Service",
    description="Backend API for synchronizing workout routines, equipment configurations, and Garmin HRM telemetry with Firestore.",
    version="2.0.0"
)

# CORS configuration
ALLOWED_ORIGINS = [origin.strip() for origin in os.getenv("ALLOWED_ORIGINS", "*").split(",") if origin.strip()]
app.add_middleware(
    CORSMiddleware,
    allow_origins=ALLOWED_ORIGINS,
    allow_credentials=False,
    allow_methods=["GET", "POST", "OPTIONS"],
    allow_headers=["Authorization", "Content-Type"],
)

# The Android app and web dashboard OAuth Client IDs
GOOGLE_CLIENT_IDS = [
    client_id.strip()
    for client_id in os.getenv("GOOGLE_CLIENT_IDS", os.getenv("GOOGLE_CLIENT_ID", "")).split(",")
    if client_id.strip()
]

# User Whitelist Configuration (case-insensitive email matching)
ALLOWED_USERS = set(
    email.strip().lower()
    for email in os.getenv("ALLOWED_USERS", "").split(",")
    if email.strip()
)

bearer_scheme = HTTPBearer(auto_error=False)


def get_authenticated_google_user(
    credentials: HTTPAuthorizationCredentials | None = Depends(bearer_scheme),
):
    """
    Validates Google OAuth ID token and strictly checks if user is on the ALLOWED_USERS whitelist.
    """
    if credentials is None or credentials.scheme.lower() != "bearer":
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Google sign-in is required",
            headers={"WWW-Authenticate": "Bearer"},
        )
    if not GOOGLE_CLIENT_IDS:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="Google sign-in is not configured on the service",
        )

    try:
        claims = google_id_token.verify_oauth2_token(
            credentials.credentials,
            GoogleRequest(),
            audience=GOOGLE_CLIENT_IDS,
        )
    except ValueError as exc:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Google credential is invalid or expired",
            headers={"WWW-Authenticate": "Bearer"},
        ) from exc
    except Exception as exc:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="Google credential verification is temporarily unavailable",
        ) from exc

    email = claims.get("email")
    if not email or claims.get("email_verified") is not True:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Google account is missing a verified email identity",
            headers={"WWW-Authenticate": "Bearer"},
        )

    # Whitelist Access Control Check (fail closed if not configured)
    if not ALLOWED_USERS:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="User allowlist is not configured on the service",
        )
    if email.strip().lower() not in ALLOWED_USERS:
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail=f"Access denied: Account '{email}' is not authorized to use this service.",
        )

    return claims


@app.get("/health", status_code=status.HTTP_200_OK)
def health_check():
    """Unauthenticated health probe for Cloud Run container lifecycle checks."""
    return {
        "status": "healthy",
        "service": "Home Calisthenics Coach API (Cloud Run + Firestore)",
        "timestamp": int(time.time() * 1000)
    }


@app.get("/api/auth/me")
def get_authenticated_profile(user: dict = Depends(get_authenticated_google_user)):
    return {
        "email": user["email"],
        "name": user.get("name", ""),
        "picture": user.get("picture", ""),
    }


@app.post("/api/sync", response_model=SyncResponseDto)
def sync_data(
    payload: SyncPayloadDto,
    user: dict = Depends(get_authenticated_google_user),
):
    """
    Bidirectional sync endpoint with Cloud Firestore:
    1. Ingests client plan, settings, and heart rate sessions.
    2. Persists them into Firestore document collections under users/{email}.
    3. Returns authoritative state back to the Android client.
    """
    now_ms = int(time.time() * 1000)
    user_id = user["email"].strip().lower()

    # 1. Sync Workout Plan
    if payload.workoutPlan:
        plan_dict = payload.workoutPlan.model_dump()
        firestore_db.save_workout_plan(
            user_id=user_id,
            plan_data=plan_dict,
            days_per_week=payload.daysPerWeek or 3,
            reset_day_of_week=payload.resetDayOfWeek or "Monday",
            updated_at=now_ms
        )

    # 2. Sync Equipment Configuration
    if payload.equipmentConfig:
        config_dict = payload.equipmentConfig.model_dump()
        firestore_db.save_equipment_config(
            user_id=user_id,
            config_data=config_dict,
            updated_at=now_ms
        )

    # 3. Ingest Training Sessions
    synced_sessions_count = 0
    if payload.trainingSessions:
        sessions_list = [s.model_dump() for s in payload.trainingSessions]
        synced_sessions_count = firestore_db.save_training_sessions(
            user_id=user_id,
            sessions_data=sessions_list,
            created_at=now_ms
        )

    # Fetch updated state from Firestore
    current_plan_data = firestore_db.get_workout_plan(user_id)
    return_plan = None
    if current_plan_data:
        days_dto = []
        for day in current_plan_data.get("days", []):
            exercises_dto = [
                ExerciseItemDto(
                    id=ex.get("id", ""),
                    name=ex.get("name", ""),
                    sets=ex.get("sets", ""),
                    reps=ex.get("reps", ""),
                    equipment=ex.get("equipment", ""),
                    notes=ex.get("notes", ""),
                    isCompleted=ex.get("isCompleted", False),
                    completedAtTimestamp=ex.get("completedAtTimestamp")
                )
                for ex in day.get("exercises", [])
            ]
            days_dto.append(
                WorkoutDayDto(
                    id=day.get("id", ""),
                    dayTitle=day.get("dayTitle", ""),
                    focus=day.get("focus", ""),
                    isExpanded=day.get("isExpanded", True),
                    exercises=exercises_dto
                )
            )
        return_plan = WorkoutPlanDto(
            title=current_plan_data.get("title", ""),
            subtitle=current_plan_data.get("subtitle", ""),
            coachTips=current_plan_data.get("coachTips", ""),
            days=days_dto
        )

    current_eq_data = firestore_db.get_equipment_config(user_id)
    return_eq = None
    if current_eq_data:
        return_eq = EquipmentConfigDto(
            hasResistanceBands=current_eq_data.get("hasResistanceBands", True),
            hasBaseBar=current_eq_data.get("hasBaseBar", True),
            hasBaseBlocks=current_eq_data.get("hasBaseBlocks", True)
        )

    all_sessions_records = firestore_db.get_training_sessions(user_id, limit=50)
    all_sessions_dto = [
        TrainingSessionDto(
            id=s.get("id", ""),
            startTime=s.get("startTime", 0),
            endTime=s.get("endTime"),
            samples=[
                {"timestamp": smp.get("timestamp", 0), "bpm": smp.get("bpm", 0)}
                for smp in s.get("samples", [])
                if isinstance(smp, dict)
            ]
        )
        for s in all_sessions_records
    ]

    return SyncResponseDto(
        status="success",
        serverTimestamp=now_ms,
        workoutPlan=return_plan,
        equipmentConfig=return_eq,
        daysPerWeek=current_plan_data.get("daysPerWeek", 3) if current_plan_data else 3,
        resetDayOfWeek=current_plan_data.get("resetDayOfWeek", "Monday") if current_plan_data else "Monday",
        totalSyncedSessions=synced_sessions_count,
        allSessions=all_sessions_dto
    )


@app.get("/api/state", response_model=SyncResponseDto)
def get_user_state(
    user: dict = Depends(get_authenticated_google_user),
):
    """Return the saved workout plan and equipment settings from Firestore."""
    user_id = user["email"].strip().lower()
    plan_data = firestore_db.get_workout_plan(user_id)
    workout_plan = None
    if plan_data:
        days_dto = [
            WorkoutDayDto(
                id=day.get("id", ""),
                dayTitle=day.get("dayTitle", ""),
                focus=day.get("focus", ""),
                isExpanded=day.get("isExpanded", True),
                exercises=[
                    ExerciseItemDto(
                        id=ex.get("id", ""),
                        name=ex.get("name", ""),
                        sets=ex.get("sets", ""),
                        reps=ex.get("reps", ""),
                        equipment=ex.get("equipment", ""),
                        notes=ex.get("notes", ""),
                        isCompleted=ex.get("isCompleted", False),
                        completedAtTimestamp=ex.get("completedAtTimestamp"),
                    )
                    for ex in day.get("exercises", [])
                ],
            )
            for day in plan_data.get("days", [])
        ]
        workout_plan = WorkoutPlanDto(
            title=plan_data.get("title", ""),
            subtitle=plan_data.get("subtitle", ""),
            coachTips=plan_data.get("coachTips", ""),
            days=days_dto
        )

    eq_data = firestore_db.get_equipment_config(user_id)
    equipment_config = None
    if eq_data:
        equipment_config = EquipmentConfigDto(
            hasResistanceBands=eq_data.get("hasResistanceBands", True),
            hasBaseBar=eq_data.get("hasBaseBar", True),
            hasBaseBlocks=eq_data.get("hasBaseBlocks", True),
        )

    return SyncResponseDto(
        status="success",
        serverTimestamp=int(time.time() * 1000),
        workoutPlan=workout_plan,
        equipmentConfig=equipment_config,
        daysPerWeek=plan_data.get("daysPerWeek", 3) if plan_data else 3,
        resetDayOfWeek=plan_data.get("resetDayOfWeek", "Monday") if plan_data else "Monday",
    )


@app.get("/api/sessions", response_model=List[dict])
def get_user_sessions(
    user: dict = Depends(get_authenticated_google_user),
):
    """Retrieve history of recorded training sessions with heart rate metrics from Firestore"""
    user_id = user["email"].strip().lower()
    records = firestore_db.get_training_sessions(user_id, limit=50)
    return records


ANALYTICS_COOLDOWN_SECONDS = 10
_last_analytics_call: dict[str, float] = {}


def _enforce_analytics_cooldown(user_id: str) -> None:
    now = time.monotonic()
    last_call = _last_analytics_call.get(user_id)
    if last_call is not None and now - last_call < ANALYTICS_COOLDOWN_SECONDS:
        raise HTTPException(
            status_code=status.HTTP_429_TOO_MANY_REQUESTS,
            detail="Please wait a few seconds before running analytics again",
            headers={"Retry-After": str(ANALYTICS_COOLDOWN_SECONDS)},
        )
    _last_analytics_call[user_id] = now


@app.post("/api/analytics", response_model=AnalyticsResponseDto)
def run_user_analytics(
    request: AnalyticsRequest,
    user: dict = Depends(get_authenticated_google_user),
):
    """Run the OpenAI analytics agent over the signed-in user's own data in Firestore."""
    user_id = user["email"].strip().lower()
    _enforce_analytics_cooldown(user_id)

    try:
        return analytics_agent.run_analytics(user_id, request.question)
    except analytics_agent.AnalyticsUnavailable as exc:
        raise HTTPException(status_code=status.HTTP_503_SERVICE_UNAVAILABLE, detail=str(exc)) from None
    except analytics_agent.AnalyticsFailed as exc:
        raise HTTPException(status_code=status.HTTP_502_BAD_GATEWAY, detail=str(exc)) from None


@app.post("/api/analytics/session", response_model=SessionAnalysisResponseDto)
def run_session_analytics(
    request: SessionAnalysisRequest,
    user: dict = Depends(get_authenticated_google_user),
):
    """Summarise one of the signed-in user's sessions and analyse each workout in it."""
    user_id = user["email"].strip().lower()
    _enforce_analytics_cooldown(user_id)

    try:
        return analytics_agent.run_session_analysis(user_id, request.sessionId)
    except analytics_agent.SessionNotFound:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Session not found") from None
    except analytics_agent.NothingToAnalyse:
        raise HTTPException(status_code=status.HTTP_422_UNPROCESSABLE_ENTITY, detail="This session has no heart-rate or exercise data to analyse") from None
    except analytics_agent.AnalyticsUnavailable as exc:
        raise HTTPException(status_code=status.HTTP_503_SERVICE_UNAVAILABLE, detail=str(exc)) from None
    except analytics_agent.AnalyticsFailed as exc:
        raise HTTPException(status_code=status.HTTP_502_BAD_GATEWAY, detail=str(exc)) from None
