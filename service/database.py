import os

from sqlalchemy import create_engine
from sqlalchemy.engine import URL, make_url
from sqlalchemy.orm import sessionmaker

from secrets_loader import get_secret


def _database_url() -> URL:
    explicit = os.getenv("DATABASE_URL")
    if explicit:
        return make_url(explicit)

    instance = os.getenv("INSTANCE_CONNECTION_NAME")
    if instance:
        return URL.create(
            "postgresql+psycopg2",
            username=os.environ["DB_USER"],
            password=get_secret("DB_PASSWORD", "DB_PASSWORD_SECRET"),
            database=os.environ["DB_NAME"],
            query={"host": f"/cloudsql/{instance}"},
        )

    # Local development fallback.
    return make_url("sqlite:///./workout_data.db")


DATABASE_URL = _database_url()
IS_SQLITE = DATABASE_URL.get_backend_name() == "sqlite"

# SQLite needs check_same_thread=False; server databases get a small pool because App Engine adds instances.
engine = create_engine(
    DATABASE_URL,
    connect_args={"check_same_thread": False} if IS_SQLITE else {},
    pool_pre_ping=True,
    **({} if IS_SQLITE else {"pool_size": 2, "max_overflow": 2, "pool_recycle": 1800}),
)

SessionLocal = sessionmaker(autocommit=False, autoflush=False, bind=engine)

def get_db():
    db = SessionLocal()
    try:
        yield db
    finally:
        db.close()
