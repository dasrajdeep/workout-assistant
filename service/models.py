import datetime
from sqlalchemy import Column, String, Integer, BigInteger, Boolean, DateTime, ForeignKey, Text
from sqlalchemy.orm import declarative_base, relationship

Base = declarative_base()

class WorkoutPlanRecord(Base):
    __tablename__ = "workout_plans"

    id = Column(String(320), primary_key=True, index=True) # e.g. "plan_user@example.com"
    user_id = Column(String(255), default="default_user", index=True)
    title = Column(String(255), nullable=False)
    subtitle = Column(String(255), nullable=True)
    coach_tips = Column(Text, nullable=True)
    days_per_week = Column(Integer, default=3)
    reset_day_of_week = Column(String(32), default="Monday")
    updated_at = Column(BigInteger, default=lambda: int(datetime.datetime.utcnow().timestamp() * 1000))

    days = relationship("WorkoutDayRecord", back_populates="plan", cascade="all, delete-orphan")


class WorkoutDayRecord(Base):
    __tablename__ = "workout_days"

    pk = Column(Integer, primary_key=True, autoincrement=True)
    id = Column(String(64), index=True) # e.g. "day_1"
    plan_id = Column(String(320), ForeignKey("workout_plans.id", ondelete="CASCADE"), index=True)
    day_title = Column(String(255), nullable=False)
    focus = Column(String(255), nullable=True)
    is_expanded = Column(Boolean, default=True)

    plan = relationship("WorkoutPlanRecord", back_populates="days")
    exercises = relationship("ExerciseItemRecord", back_populates="day", cascade="all, delete-orphan", foreign_keys="[ExerciseItemRecord.day_pk]")


class ExerciseItemRecord(Base):
    __tablename__ = "exercise_items"

    pk = Column(Integer, primary_key=True, autoincrement=True)
    id = Column(String(64), index=True) # Exercise ID (e.g. UUID)
    day_pk = Column(Integer, ForeignKey("workout_days.pk", ondelete="CASCADE"), index=True)
    day_id = Column(String(64), index=True)
    name = Column(String(255), nullable=False)
    sets = Column(String(64), nullable=False)
    reps = Column(String(64), nullable=False)
    equipment = Column(String(255), nullable=False)
    notes = Column(Text, default="")
    is_completed = Column(Boolean, default=False)
    completed_at_timestamp = Column(BigInteger, nullable=True)

    day = relationship("WorkoutDayRecord", back_populates="exercises")


class TrainingSessionRecord(Base):
    __tablename__ = "training_sessions"

    id = Column(String(64), primary_key=True, index=True)
    user_id = Column(String(255), default="default_user", index=True)
    start_time = Column(BigInteger, nullable=False)
    end_time = Column(BigInteger, nullable=True)
    avg_bpm = Column(Integer, nullable=True)
    max_bpm = Column(Integer, nullable=True)
    min_bpm = Column(Integer, nullable=True)
    sample_count = Column(Integer, default=0)
    samples_json = Column(Text, nullable=True) # Full HR samples serialized
    created_at = Column(BigInteger, default=lambda: int(datetime.datetime.utcnow().timestamp() * 1000))


class EquipmentConfigRecord(Base):
    __tablename__ = "equipment_configs"

    user_id = Column(String(255), primary_key=True, index=True)
    has_resistance_bands = Column(Boolean, default=True)
    has_base_bar = Column(Boolean, default=True)
    has_base_blocks = Column(Boolean, default=True)
    updated_at = Column(BigInteger, default=lambda: int(datetime.datetime.utcnow().timestamp() * 1000))
