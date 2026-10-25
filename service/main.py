import json
import os
import time
from typing import List
from fastapi import FastAPI, Depends, HTTPException, status
from fastapi.middleware.cors import CORSMiddleware
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from sqlalchemy import text
from sqlalchemy.orm import Session
from google.auth.transport.requests import Request as GoogleRequest
from google.oauth2 import id_token as google_id_token

import analytics_agent

from database import engine, get_db
from models import (
    Base,
    WorkoutPlanRecord,
    WorkoutDayRecord,
    ExerciseItemRecord,
    TrainingSessionRecord,
    EquipmentConfigRecord
)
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

# Production runs init_db.py once instead, so concurrent instances do not race on DDL.
if os.getenv("AUTO_CREATE_TABLES", "1") == "1":
    Base.metadata.create_all(bind=engine)

app = FastAPI(
    title="Home Calisthenics Coach Sync Service",
    description="Backend API for synchronizing workout routines, equipment configurations, and Garmin HRM telemetry.",
    version="1.0.0"
)

# Auth uses a bearer header, not cookies, so credentials stay off; the default allows any origin for local development.
ALLOWED_ORIGINS = [origin.strip() for origin in os.getenv("ALLOWED_ORIGINS", "*").split(",") if origin.strip()]
app.add_middleware(
    CORSMiddleware,
    allow_origins=ALLOWED_ORIGINS,
    allow_credentials=False,
    allow_methods=["GET", "POST", "OPTIONS"],
    allow_headers=["Authorization", "Content-Type"],
)

# The Android app and the dashboard sign in with different OAuth clients, so several audiences are accepted.
GOOGLE_CLIENT_IDS = [
    client_id.strip()
    for client_id in os.getenv("GOOGLE_CLIENT_IDS", os.getenv("GOOGLE_CLIENT_ID", "")).split(",")
    if client_id.strip()
]
bearer_scheme = HTTPBearer(auto_error=False)


def get_authenticated_google_user(
    credentials: HTTPAuthorizationCredentials | None = Depends(bearer_scheme),
):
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

    if not claims.get("email") or claims.get("email_verified") is not True:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Google account is missing a verified identity",
            headers={"WWW-Authenticate": "Bearer"},
        )
    return claims


@app.get("/api/auth/me")
def get_authenticated_profile(user: dict = Depends(get_authenticated_google_user)):
    return {
        "email": user["email"],
        "name": user.get("name", ""),
        "picture": user.get("picture", ""),
    }

@app.get("/health", status_code=status.HTTP_200_OK)
def health_check():
    return {"status": "healthy", "service": "Home Calisthenics Coach API", "timestamp": int(time.time() * 1000)}

@app.get("/health/db")
def database_health(db: Session = Depends(get_db)):
    try:
        db.execute(text("SELECT 1"))
    except Exception:
        raise HTTPException(status_code=status.HTTP_503_SERVICE_UNAVAILABLE, detail="Database unavailable") from None
    return {"status": "healthy"}

@app.post("/api/sync", response_model=SyncResponseDto)
def sync_data(
    payload: SyncPayloadDto,
    user: dict = Depends(get_authenticated_google_user),
    db: Session = Depends(get_db),
):
    """
    Bidirectional sync endpoint:
    1. Ingests client plan, settings, and heart rate sessions.
    2. Persists them into relational SQL tables.
    3. Returns the latest authoritative state back to the Android client.
    """
    now_ms = int(time.time() * 1000)
    user_id = user["email"]  # payload.userId is ignored: the owner comes from the verified token.

    # 1. Sync Workout Plan
    if payload.workoutPlan:
        plan_dto = payload.workoutPlan
        plan_id = f"plan_{user_id}"

        # Delete existing plan days/exercises and replace with incoming authoritative plan
        existing_plan = db.query(WorkoutPlanRecord).filter(WorkoutPlanRecord.id == plan_id).first()
        if not existing_plan:
            existing_plan = WorkoutPlanRecord(id=plan_id, user_id=user_id)
            db.add(existing_plan)

        existing_plan.title = plan_dto.title
        existing_plan.subtitle = plan_dto.subtitle or ""
        existing_plan.coach_tips = plan_dto.coachTips or ""
        existing_plan.days_per_week = payload.daysPerWeek or 3
        existing_plan.reset_day_of_week = payload.resetDayOfWeek or "Monday"
        existing_plan.updated_at = now_ms

        # Cleanly wipe existing days & exercises for this plan before inserting fresh state
        day_pks = [d.pk for d in db.query(WorkoutDayRecord.pk).filter(WorkoutDayRecord.plan_id == plan_id).all()]
        if day_pks:
            db.query(ExerciseItemRecord).filter(ExerciseItemRecord.day_pk.in_(day_pks)).delete(synchronize_session=False)
            db.query(WorkoutDayRecord).filter(WorkoutDayRecord.plan_id == plan_id).delete(synchronize_session=False)
        db.flush()

        for day_dto in plan_dto.days:
            day_record = WorkoutDayRecord(
                id=day_dto.id,
                plan_id=plan_id,
                day_title=day_dto.dayTitle,
                focus=day_dto.focus or "",
                is_expanded=day_dto.isExpanded if day_dto.isExpanded is not None else True
            )
            db.add(day_record)
            db.flush() # Populate day_record.pk

            for ex_dto in day_dto.exercises:
                ex_record = ExerciseItemRecord(
                    id=ex_dto.id,
                    day_pk=day_record.pk,
                    day_id=day_dto.id,
                    name=ex_dto.name,
                    sets=ex_dto.sets,
                    reps=ex_dto.reps,
                    equipment=ex_dto.equipment,
                    notes=ex_dto.notes or "",
                    is_completed=ex_dto.isCompleted or False,
                    completed_at_timestamp=ex_dto.completedAtTimestamp
                )
                db.add(ex_record)

    # 2. Sync Equipment Configuration
    if payload.equipmentConfig:
        eq_dto = payload.equipmentConfig
        eq_record = db.query(EquipmentConfigRecord).filter(EquipmentConfigRecord.user_id == user_id).first()
        if not eq_record:
            eq_record = EquipmentConfigRecord(user_id=user_id)
            db.add(eq_record)

        eq_record.has_resistance_bands = eq_dto.hasResistanceBands
        eq_record.has_base_bar = eq_dto.hasBaseBar
        eq_record.has_base_blocks = eq_dto.hasBaseBlocks
        eq_record.updated_at = now_ms

    # 3. Ingest Training Sessions with Garmin HRM Telemetry
    synced_sessions_count = 0
    if payload.trainingSessions:
        for session_dto in payload.trainingSessions:
            existing_sess = db.query(TrainingSessionRecord).filter(TrainingSessionRecord.id == session_dto.id).first()
            if not existing_sess:
                bpms = [s.bpm for s in session_dto.samples]
                avg_bpm = int(sum(bpms) / len(bpms)) if bpms else None
                max_bpm = max(bpms) if bpms else None
                min_bpm = min(bpms) if bpms else None
                samples_json = json.dumps([{"timestamp": s.timestamp, "bpm": s.bpm} for s in session_dto.samples])

                new_sess = TrainingSessionRecord(
                    id=session_dto.id,
                    user_id=user_id,
                    start_time=session_dto.startTime,
                    end_time=session_dto.endTime,
                    avg_bpm=avg_bpm,
                    max_bpm=max_bpm,
                    min_bpm=min_bpm,
                    sample_count=len(session_dto.samples),
                    samples_json=samples_json,
                    created_at=now_ms
                )
                db.add(new_sess)
                synced_sessions_count += 1

    db.commit()

    # Query back the latest state to return to client
    current_plan_record = db.query(WorkoutPlanRecord).filter(WorkoutPlanRecord.user_id == user_id).first()
    return_plan = None
    if current_plan_record:
        days_dto = []
        for day in current_plan_record.days:
            exercises_dto = [
                ExerciseItemDto(
                    id=ex.id,
                    name=ex.name,
                    sets=ex.sets,
                    reps=ex.reps,
                    equipment=ex.equipment,
                    notes=ex.notes,
                    isCompleted=ex.is_completed,
                    completedAtTimestamp=ex.completed_at_timestamp
                )
                for ex in day.exercises
            ]
            days_dto.append(
                WorkoutDayDto(
                    id=day.id,
                    dayTitle=day.day_title,
                    focus=day.focus,
                    isExpanded=day.is_expanded,
                    exercises=exercises_dto
                )
            )

        return_plan = WorkoutPlanDto(
            title=current_plan_record.title,
            subtitle=current_plan_record.subtitle,
            coachTips=current_plan_record.coach_tips,
            days=days_dto
        )

    current_eq = db.query(EquipmentConfigRecord).filter(EquipmentConfigRecord.user_id == user_id).first()
    return_eq = None
    if current_eq:
        return_eq = EquipmentConfigDto(
            hasResistanceBands=current_eq.has_resistance_bands,
            hasBaseBar=current_eq.has_base_bar,
            hasBaseBlocks=current_eq.has_base_blocks
        )

    # Fetch full history of user's training sessions from the database
    all_sess_records = db.query(TrainingSessionRecord).filter(
        TrainingSessionRecord.user_id == user_id
    ).order_by(TrainingSessionRecord.start_time.desc()).all()

    all_sessions_dto = []
    for s_rec in all_sess_records:
        samples_list = []
        if s_rec.samples_json:
            try:
                raw_samples = json.loads(s_rec.samples_json)
                samples_list = [
                    {"timestamp": s.get("timestamp", 0), "bpm": s.get("bpm", 0)}
                    for s in raw_samples
                ]
            except Exception:
                pass
        all_sessions_dto.append(
            TrainingSessionDto(
                id=s_rec.id,
                startTime=s_rec.start_time,
                endTime=s_rec.end_time,
                samples=samples_list
            )
        )

    return SyncResponseDto(
        status="success",
        serverTimestamp=now_ms,
        workoutPlan=return_plan,
        equipmentConfig=return_eq,
        daysPerWeek=current_plan_record.days_per_week if current_plan_record else 3,
        resetDayOfWeek=current_plan_record.reset_day_of_week if current_plan_record else "Monday",
        totalSyncedSessions=synced_sessions_count,
        allSessions=all_sessions_dto
    )

@app.get("/api/state", response_model=SyncResponseDto)
def get_user_state(
    user: dict = Depends(get_authenticated_google_user),
    db: Session = Depends(get_db),
):
    """Return the saved workout plan and equipment settings without mutating state."""
    user_id = user["email"]
    plan_record = db.query(WorkoutPlanRecord).filter(WorkoutPlanRecord.user_id == user_id).first()
    workout_plan = None
    if plan_record:
        workout_plan = WorkoutPlanDto(
            title=plan_record.title,
            subtitle=plan_record.subtitle,
            coachTips=plan_record.coach_tips,
            days=[
                WorkoutDayDto(
                    id=day.id,
                    dayTitle=day.day_title,
                    focus=day.focus,
                    isExpanded=day.is_expanded,
                    exercises=[
                        ExerciseItemDto(
                            id=exercise.id,
                            name=exercise.name,
                            sets=exercise.sets,
                            reps=exercise.reps,
                            equipment=exercise.equipment,
                            notes=exercise.notes,
                            isCompleted=exercise.is_completed,
                            completedAtTimestamp=exercise.completed_at_timestamp,
                        )
                        for exercise in day.exercises
                    ],
                )
                for day in plan_record.days
            ],
        )

    equipment_record = db.query(EquipmentConfigRecord).filter(
        EquipmentConfigRecord.user_id == user_id
    ).first()
    equipment_config = None
    if equipment_record:
        equipment_config = EquipmentConfigDto(
            hasResistanceBands=equipment_record.has_resistance_bands,
            hasBaseBar=equipment_record.has_base_bar,
            hasBaseBlocks=equipment_record.has_base_blocks,
        )

    return SyncResponseDto(
        status="success",
        serverTimestamp=int(time.time() * 1000),
        workoutPlan=workout_plan,
        equipmentConfig=equipment_config,
        daysPerWeek=plan_record.days_per_week if plan_record else 3,
        resetDayOfWeek=plan_record.reset_day_of_week if plan_record else "Monday",
    )


@app.get("/api/sessions", response_model=List[dict])
def get_user_sessions(
    user: dict = Depends(get_authenticated_google_user),
    db: Session = Depends(get_db),
):
    """Retrieve full history of recorded training sessions with heart rate metrics"""
    user_id = user["email"]
    records = db.query(TrainingSessionRecord).filter(
        TrainingSessionRecord.user_id == user_id
    ).order_by(TrainingSessionRecord.start_time.desc()).all()

    sessions = []
    for record in records:
        samples = []
        if record.samples_json:
            try:
                samples = json.loads(record.samples_json)
            except (json.JSONDecodeError, TypeError):
                samples = []
        sessions.append(
            {
                "id": record.id,
                "startTime": record.start_time,
                "endTime": record.end_time,
                "avgBpm": record.avg_bpm,
                "maxBpm": record.max_bpm,
                "minBpm": record.min_bpm,
                "sampleCount": record.sample_count,
                "createdAt": record.created_at,
                "samples": samples,
            }
        )
    return sessions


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
    db: Session = Depends(get_db),
):
    """Run the OpenAI analytics agent over the signed-in user's own data."""
    user_id = user["email"]
    _enforce_analytics_cooldown(user_id)

    try:
        return analytics_agent.run_analytics(db, user_id, request.question)
    except analytics_agent.AnalyticsUnavailable as exc:
        raise HTTPException(status_code=status.HTTP_503_SERVICE_UNAVAILABLE, detail=str(exc)) from None
    except analytics_agent.AnalyticsFailed as exc:
        raise HTTPException(status_code=status.HTTP_502_BAD_GATEWAY, detail=str(exc)) from None


@app.post("/api/analytics/session", response_model=SessionAnalysisResponseDto)
def run_session_analytics(
    request: SessionAnalysisRequest,
    user: dict = Depends(get_authenticated_google_user),
    db: Session = Depends(get_db),
):
    """Summarise one of the signed-in user's sessions and analyse each workout in it."""
    user_id = user["email"]
    _enforce_analytics_cooldown(user_id)

    try:
        return analytics_agent.run_session_analysis(db, user_id, request.sessionId)
    except analytics_agent.SessionNotFound:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Session not found") from None
    except analytics_agent.NothingToAnalyse:
        raise HTTPException(status_code=status.HTTP_422_UNPROCESSABLE_ENTITY, detail="This session has no heart-rate or exercise data to analyse") from None
    except analytics_agent.AnalyticsUnavailable as exc:
        raise HTTPException(status_code=status.HTTP_503_SERVICE_UNAVAILABLE, detail=str(exc)) from None
    except analytics_agent.AnalyticsFailed as exc:
        raise HTTPException(status_code=status.HTTP_502_BAD_GATEWAY, detail=str(exc)) from None
