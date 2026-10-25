import os
from functools import lru_cache
from typing import Optional


@lru_cache(maxsize=None)
def get_secret(env_name: str, secret_env_name: str) -> Optional[str]:
    """Reads a value from an environment variable, else from the Secret Manager version named by another variable."""
    value = os.getenv(env_name)
    if value:
        return value

    resource = os.getenv(secret_env_name)
    if not resource:
        return None

    from google.cloud import secretmanager

    client = secretmanager.SecretManagerServiceClient()
    return client.access_secret_version(request={"name": resource}).payload.data.decode("utf-8").strip()
