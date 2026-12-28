"""Environment-only configuration; credentials are resolved by Google ADC."""
from typing import Literal
from pydantic import Field
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_prefix="SHOPEASE_", extra="ignore")
    environment: Literal["development", "production"] = "development"
    firebase_project_id: str = Field(default="shop-ease-228e9", pattern=r"^[a-z][a-z0-9-]{4,28}[a-z0-9]$")
    firestore_timeout_seconds: float = Field(default=4.0, gt=0, le=15)
    firebase_http_timeout_seconds: float = Field(default=5.0, gt=0, le=30)

    @property
    def docs_enabled(self) -> bool:
        return self.environment == "development"
