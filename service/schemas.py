from typing import List, Optional
from pydantic import BaseModel, Field

class ExerciseItemDto(BaseModel):
    id: str
    name: str
    sets: str
    reps: str
    equipment: str
    notes: Optional[str] = ""
    isCompleted: Optional[bool] = False
    completedAtTimestamp: Optional[int] = None

class WorkoutDayDto(BaseModel):
    id: str
    dayTitle: str
    focus: Optional[str] = ""
    exercises: List[ExerciseItemDto] = []
    isExpanded: Optional[bool] = True

class WorkoutPlanDto(BaseModel):
    title: str
    subtitle: Optional[str] = ""
    days: List[WorkoutDayDto] = []
    coachTips: Optional[str] = ""

class EquipmentConfigDto(BaseModel):
    hasResistanceBands: bool = True
    hasBaseBar: bool = True
    hasBaseBlocks: bool = True

class HeartRateSampleDto(BaseModel):
    timestamp: int
    bpm: int

class TrainingSessionDto(BaseModel):
    id: str
    startTime: int
    endTime: Optional[int] = None
    samples: List[HeartRateSampleDto] = []

class SyncPayloadDto(BaseModel):
    userId: str = "default_user"
    workoutPlan: Optional[WorkoutPlanDto] = None
    equipmentConfig: Optional[EquipmentConfigDto] = None
    daysPerWeek: Optional[int] = 3
    resetDayOfWeek: Optional[str] = "Monday"
    trainingSessions: Optional[List[TrainingSessionDto]] = []
    lastSyncTimestamp: Optional[int] = 0

class SyncResponseDto(BaseModel):
    status: str = "success"
    serverTimestamp: int
    workoutPlan: Optional[WorkoutPlanDto] = None
    equipmentConfig: Optional[EquipmentConfigDto] = None
    daysPerWeek: Optional[int] = None
    resetDayOfWeek: Optional[str] = None
    totalSyncedSessions: int = 0
    allSessions: List[TrainingSessionDto] = []

class AnalyticsRequest(BaseModel):
    question: Optional[str] = Field(default=None, max_length=500)

class AnalyticsInsightDto(BaseModel):
    title: str
    detail: str
    category: str

class AnalyticsResponseDto(BaseModel):
    summary: str
    insights: List[AnalyticsInsightDto] = []
    recommendations: List[str] = []
    dataGaps: List[str] = []
    model: str
    generatedAt: int

class SessionAnalysisRequest(BaseModel):
    sessionId: str = Field(min_length=1, max_length=64)

class WorkoutAnalysisDto(BaseModel):
    position: int
    exerciseId: str
    name: str
    analysis: str

class SessionAnalysisResponseDto(BaseModel):
    sessionId: str
    summary: str
    workouts: List[WorkoutAnalysisDto] = []
    model: str
    generatedAt: int
