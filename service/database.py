import os
from sqlalchemy import create_engine
from sqlalchemy.orm import sessionmaker

# Supports PostgreSQL (or fallback SQLite if running locally for dev testing)
DATABASE_URL = os.getenv("DATABASE_URL", "sqlite:///./workout_data.db")

# SQLite requires connect_args check_same_thread=False
connect_args = {"check_same_thread": False} if DATABASE_URL.startswith("sqlite") else {}

engine = create_engine(
    DATABASE_URL,
    connect_args=connect_args,
    pool_pre_ping=True
)

SessionLocal = sessionmaker(autocommit=False, autoflush=False, bind=engine)

def get_db():
    db = SessionLocal()
    try:
        yield db
    finally:
        db.close()
