import os
import json
import logging
from typing import Optional, List, Dict, Any
from google.cloud import firestore

logger = logging.getLogger("firestore_db")

_db_client: Optional[firestore.Client] = None

def get_firestore_client() -> firestore.Client:
    """
    Returns a singleton Firestore client.
    Supports FIRESTORE_EMULATOR_HOST for local development / testing.
    In Cloud Run, automatically authenticates using default Application Credentials.
    """
    global _db_client
    if _db_client is None:
        project_id = os.getenv("GOOGLE_CLOUD_PROJECT", os.getenv("GCP_PROJECT", "your-gcp-project-id"))
        database_id = os.getenv("FIRESTORE_DATABASE", "your-firestore-database-id")
        try:
            # Check for explicitly supplied gcloud credentials or application default
            credentials = None
            token = os.getenv("GCLOUD_AUTH_TOKEN")
            if token:
                import google.oauth2.credentials
                credentials = google.oauth2.credentials.Credentials(token)

            _db_client = firestore.Client(project=project_id, database=database_id, credentials=credentials)
            logger.info("Connected to Firestore (project=%s, db=%s)", project_id, database_id)
        except Exception as exc:
            logger.error("Failed to initialize Firestore client: %s", exc)
            raise
    return _db_client


# ---------------------------------------------------------
# Workout Plan Operations
# Path: users/{user_id}/plans/current
# ---------------------------------------------------------

def save_workout_plan(user_id: str, plan_data: Dict[str, Any], days_per_week: int, reset_day_of_week: str, updated_at: int):
    client = get_firestore_client()
    doc_ref = client.collection("users").document(user_id).collection("plans").document("current")

    payload = {
        "title": plan_data.get("title", ""),
        "subtitle": plan_data.get("subtitle", ""),
        "coachTips": plan_data.get("coachTips", ""),
        "daysPerWeek": days_per_week,
        "resetDayOfWeek": reset_day_of_week,
        "updatedAt": updated_at,
        "days": plan_data.get("days", [])
    }
    doc_ref.set(payload)
    return payload


def get_workout_plan(user_id: str) -> Optional[Dict[str, Any]]:
    client = get_firestore_client()
    doc = client.collection("users").document(user_id).collection("plans").document("current").get()
    if not doc.exists:
        return None
    return doc.to_dict()


# ---------------------------------------------------------
# Equipment Configuration Operations
# Path: users/{user_id}/equipment/config
# ---------------------------------------------------------

def save_equipment_config(user_id: str, config_data: Dict[str, Any], updated_at: int):
    client = get_firestore_client()
    doc_ref = client.collection("users").document(user_id).collection("equipment").document("config")

    payload = {
        "hasResistanceBands": bool(config_data.get("hasResistanceBands", True)),
        "hasBaseBar": bool(config_data.get("hasBaseBar", True)),
        "hasBaseBlocks": bool(config_data.get("hasBaseBlocks", True)),
        "updatedAt": updated_at
    }
    doc_ref.set(payload)
    return payload


def get_equipment_config(user_id: str) -> Optional[Dict[str, Any]]:
    client = get_firestore_client()
    doc = client.collection("users").document(user_id).collection("equipment").document("config").get()
    if not doc.exists:
        return None
    return doc.to_dict()


# ---------------------------------------------------------
# Training Sessions Operations
# Path: users/{user_id}/sessions/{session_id}
# ---------------------------------------------------------

def save_training_sessions(user_id: str, sessions_data: List[Dict[str, Any]], created_at: int) -> int:
    client = get_firestore_client()
    sessions_coll = client.collection("users").document(user_id).collection("sessions")

    saved_count = 0
    for sess in sessions_data:
        sess_id = sess.get("id")
        if not sess_id:
            continue

        doc_ref = sessions_coll.document(sess_id)
        if doc_ref.get().exists:
            continue

        samples = sess.get("samples", [])
        bpms = [s.get("bpm") for s in samples if isinstance(s, dict) and s.get("bpm") is not None]
        avg_bpm = int(sum(bpms) / len(bpms)) if bpms else None
        max_bpm = max(bpms) if bpms else None
        min_bpm = min(bpms) if bpms else None

        doc_payload = {
            "id": sess_id,
            "startTime": sess.get("startTime", 0),
            "endTime": sess.get("endTime"),
            "avgBpm": avg_bpm,
            "maxBpm": max_bpm,
            "minBpm": min_bpm,
            "sampleCount": len(samples),
            "samples": samples,
            "createdAt": created_at
        }
        doc_ref.set(doc_payload)
        saved_count += 1

    return saved_count


def get_training_sessions(user_id: str, limit: int = 50) -> List[Dict[str, Any]]:
    client = get_firestore_client()
    sessions_coll = client.collection("users").document(user_id).collection("sessions")

    docs = sessions_coll.order_by("startTime", direction=firestore.Query.DESCENDING).limit(limit).stream()
    results = []
    for doc in docs:
        data = doc.to_dict()
        results.append(data)
    return results


def get_session_by_id(user_id: str, session_id: str) -> Optional[Dict[str, Any]]:
    client = get_firestore_client()
    doc = client.collection("users").document(user_id).collection("sessions").document(session_id).get()
    if not doc.exists:
        return None
    return doc.to_dict()
