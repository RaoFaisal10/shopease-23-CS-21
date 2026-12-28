"""Lazy, process-local Admin SDK adapter. No client-supplied identity or credentials."""
import os
from dataclasses import dataclass
from threading import RLock
from types import ModuleType
from typing import Any, Callable
from uuid import uuid4

from app.config import Settings
from app.errors import ApiError, unauthorized, unavailable


@dataclass(frozen=True)
class SDK:
    admin: ModuleType
    auth: ModuleType
    firestore: ModuleType


def load_sdk() -> SDK:
    import firebase_admin
    from firebase_admin import auth, firestore
    return SDK(firebase_admin, auth, firestore)


class FirebaseGateway:
    def __init__(self, settings: Settings, loader: Callable[[], SDK] = load_sdk):
        self.settings, self._loader = settings, loader
        self._lock = RLock()
        self._sdk: SDK | None = None
        self._app: Any = None
        self._client: Any = None
        self._name = f"shopease-{uuid4().hex}"

    @staticmethod
    def _check_environment():
        # Emulator auth accepts unsigned tokens. This phase intentionally supports
        # real Firebase only; tests inject doubles and never contact production.
        if any(os.environ.get(key) for key in ("FIREBASE_AUTH_EMULATOR_HOST", "FIRESTORE_EMULATOR_HOST")):
            raise unavailable()

    def _initialized(self):
        self._check_environment()
        with self._lock:
            if self._app is None:
                try:
                    sdk = self._loader()
                    app = sdk.admin.initialize_app(options={
                        "projectId": self.settings.firebase_project_id,
                        "httpTimeout": self.settings.firebase_http_timeout_seconds,
                    }, name=self._name)
                    self._sdk, self._app = sdk, app
                except Exception:
                    raise unavailable() from None
            return self._sdk, self._app

    def firestore(self):
        with self._lock:
            sdk, app = self._initialized()
            if self._client is None:
                try:
                    self._client = sdk.firestore.client(app=app)
                except Exception:
                    raise unavailable() from None
            return self._client

    def verify_token(self, token: str) -> str:
        sdk, app = self._initialized()
        try:
            claims = sdk.auth.verify_id_token(token, app=app, check_revoked=True)
        except Exception as exc:
            # Certificate fetch failures can subclass InvalidIdTokenError.
            unavailable_types = tuple(t for name in ("CertificateFetchError",) if isinstance(t := getattr(sdk.auth, name, None), type))
            rejected_types = tuple(t for name in ("InvalidIdTokenError", "ExpiredIdTokenError", "RevokedIdTokenError", "UserDisabledError", "UserNotFoundError", "TenantIdMismatchError") if isinstance(t := getattr(sdk.auth, name, None), type))
            if isinstance(exc, unavailable_types):
                raise unavailable() from None
            if isinstance(exc, rejected_types):
                raise unauthorized() from None
            raise unavailable() from None
        # SDK validates signature, expiry, issuer, and audience. These checks are
        # defense in depth and enforce the identity contract for all adapters.
        if not isinstance(claims, dict):
            raise unauthorized()
        uid = claims.get("uid")
        if (not isinstance(uid, str) or not uid or len(uid) > 128 or "/" in uid
                or uid in (".", "..") or claims.get("sub") != uid
                or claims.get("aud") != self.settings.firebase_project_id
                or claims.get("iss") != f"https://securetoken.google.com/{self.settings.firebase_project_id}"):
            raise unauthorized()
        return uid

    def check_ready(self):
        # One bounded, read-only query. Empty collection is a valid response.
        try:
            self.firestore().collection("products").limit(1).get(retry=None, timeout=self.settings.firestore_timeout_seconds)
        except ApiError:
            raise
        except Exception:
            raise unavailable() from None

    def close(self):
        with self._lock:
            if self._app is not None:
                try:
                    self._sdk.admin.delete_app(self._app)
                finally:
                    self._app = self._sdk = self._client = None
