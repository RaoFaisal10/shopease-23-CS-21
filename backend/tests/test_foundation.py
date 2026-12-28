from concurrent.futures import ThreadPoolExecutor
from types import SimpleNamespace
from unittest.mock import Mock

import pytest
from fastapi.testclient import TestClient
from pydantic import ValidationError

from app.config import Settings
from app.database.firebase import FirebaseGateway, SDK
from app.main import create_app
from app.repositories.base import FirestoreRepository

PROJECT = "shop-ease-228e9"
TOKEN = "header.payload.signature"
HEADERS = {"Authorization": f"Bearer {TOKEN}"}


class InvalidIdTokenError(Exception): pass
class ExpiredIdTokenError(InvalidIdTokenError): pass
class RevokedIdTokenError(InvalidIdTokenError): pass
class CertificateFetchError(InvalidIdTokenError): pass
class UserDisabledError(Exception): pass
class UserNotFoundError(Exception): pass
class TenantIdMismatchError(Exception): pass


@pytest.fixture(autouse=True)
def isolated_environment(monkeypatch):
    for key in ("FIREBASE_AUTH_EMULATOR_HOST", "FIRESTORE_EMULATOR_HOST", "GOOGLE_APPLICATION_CREDENTIALS", "SHOPEASE_FIREBASE_PROJECT_ID", "SHOPEASE_ENVIRONMENT", "SHOPEASE_FIRESTORE_TIMEOUT_SECONDS", "SHOPEASE_FIREBASE_HTTP_TIMEOUT_SECONDS"):
        monkeypatch.delenv(key, raising=False)


@pytest.fixture
def fixture():
    settings = Settings()
    admin = Mock()
    auth = SimpleNamespace(**{c.__name__: c for c in (InvalidIdTokenError, ExpiredIdTokenError, RevokedIdTokenError, CertificateFetchError, UserDisabledError, UserNotFoundError, TenantIdMismatchError)})
    auth.verify_id_token = Mock(return_value={"uid": "customer-1", "sub": "customer-1", "aud": PROJECT, "iss": f"https://securetoken.google.com/{PROJECT}", "email": "private@example.test"})
    firestore = Mock()
    query = firestore.client.return_value.collection.return_value.limit.return_value
    query.get.return_value = []
    loader = Mock(return_value=SDK(admin, auth, firestore))
    gateway = FirebaseGateway(settings, loader)
    return SimpleNamespace(settings=settings, admin=admin, auth=auth, firestore=firestore, query=query, loader=loader, gateway=gateway)


@pytest.fixture
def client(fixture):
    with TestClient(create_app(fixture.settings, fixture.gateway)) as client:
        yield client


def test_liveness_is_independent(client, fixture):
    assert client.get("/health").json() == {"status": "ok"}
    fixture.loader.assert_not_called()


def test_readiness_empty_collection(client, fixture):
    assert client.get("/ready").json() == {"status": "ready"}
    fixture.admin.initialize_app.assert_called_once()
    assert fixture.admin.initialize_app.call_args.kwargs["options"] == {"projectId": PROJECT, "httpTimeout": 5.0}
    fixture.firestore.client.assert_called_once_with(app=fixture.admin.initialize_app.return_value)
    fixture.firestore.client.return_value.collection.assert_called_once_with("products")
    fixture.firestore.client.return_value.collection.return_value.limit.assert_called_once_with(1)
    fixture.query.get.assert_called_once_with(retry=None, timeout=4.0)


def test_readiness_failure_does_not_leak(client, fixture):
    fixture.query.get.side_effect = RuntimeError("secret credential detail")
    response = client.get("/ready")
    assert response.status_code == 503
    assert response.json()["error"]["code"] == "dependency_unavailable"
    assert "secret" not in response.text
    assert client.get("/health").status_code == 200


def test_missing_sdk(client, fixture):
    fixture.loader.side_effect = ModuleNotFoundError("firebase_admin")
    assert client.get("/ready").status_code == 503
    assert client.get("/api/v1/auth/me", headers=HEADERS).status_code == 503
    assert client.get("/health").status_code == 200


def test_initialization_retries_after_failure(client, fixture):
    fixture.loader.side_effect = [RuntimeError("unavailable"), SDK(fixture.admin, fixture.auth, fixture.firestore)]
    assert client.get("/ready").status_code == 503
    assert client.get("/ready").status_code == 200


def test_identity_uses_verified_uid_only(client, fixture):
    response = client.get("/api/v1/auth/me?uid=attacker", headers=HEADERS)
    assert response.status_code == 200
    assert response.json() == {"uid": "customer-1"}
    assert response.headers["cache-control"] == "no-store"
    fixture.auth.verify_id_token.assert_called_once_with(TOKEN, app=fixture.admin.initialize_app.return_value, check_revoked=True)


@pytest.mark.parametrize("header", [None, "Basic abc", "Bearer", "Bearer not-a-jwt", "Bearer a.b.c d", "Bearer " + "x" * 8193 + ".b.c"])
def test_missing_or_malformed_bearer(client, fixture, header):
    response = client.get("/api/v1/auth/me", headers={} if header is None else {"Authorization": header})
    assert response.status_code == 401
    assert response.headers["www-authenticate"] == "Bearer"
    assert response.json()["error"]["code"] == "unauthenticated"
    fixture.loader.assert_not_called()


@pytest.mark.parametrize("error", [InvalidIdTokenError, ExpiredIdTokenError, RevokedIdTokenError, UserDisabledError, UserNotFoundError, TenantIdMismatchError])
def test_invalid_revoked_expired_disabled(client, fixture, error):
    fixture.auth.verify_id_token.side_effect = error("sensitive token")
    response = client.get("/api/v1/auth/me", headers=HEADERS)
    assert response.status_code == 401
    assert "sensitive" not in response.text


@pytest.mark.parametrize("error", [CertificateFetchError, TimeoutError, RuntimeError])
def test_auth_provider_failure(client, fixture, error):
    fixture.auth.verify_id_token.side_effect = error("internal detail")
    response = client.get("/api/v1/auth/me", headers=HEADERS)
    assert response.status_code == 503
    assert "internal detail" not in response.text


@pytest.mark.parametrize("changes", [{"uid": ""}, {"uid": 3}, {"uid": "a/b", "sub": "a/b"}, {"uid": "..", "sub": ".."}, {"uid": "x" * 129, "sub": "x" * 129}, {"sub": "other"}, {"aud": "other-project"}, {"iss": "https://securetoken.google.com/other-project"}])
def test_claim_contract(client, fixture, changes):
    fixture.auth.verify_id_token.return_value.update(changes)
    assert client.get("/api/v1/auth/me", headers=HEADERS).status_code == 401


@pytest.mark.parametrize("key", ["FIREBASE_AUTH_EMULATOR_HOST", "FIRESTORE_EMULATOR_HOST"])
def test_emulator_environment_fails_closed(client, fixture, monkeypatch, key):
    monkeypatch.setenv(key, "localhost:9099")
    assert client.get("/ready").status_code == 503
    assert client.get("/api/v1/auth/me", headers=HEADERS).status_code == 503
    fixture.loader.assert_not_called()


def test_emulator_rejected_after_init(client, fixture, monkeypatch):
    assert client.get("/ready").status_code == 200
    monkeypatch.setenv("FIREBASE_AUTH_EMULATOR_HOST", "localhost:9099")
    assert client.get("/api/v1/auth/me", headers=HEADERS).status_code == 503


def test_openapi_and_docs(client, fixture):
    schema = client.get("/openapi.json").json()
    assert set(schema["paths"]) == {"/health", "/ready", "/api/v1/auth/me"}
    assert schema["components"]["securitySchemes"]["FirebaseIDToken"]["scheme"] == "bearer"
    assert schema["paths"]["/api/v1/auth/me"]["get"]["security"] == [{"FirebaseIDToken": []}]
    assert client.get("/docs").status_code == 200
    fixture.loader.assert_not_called()


def test_production_disables_docs(fixture):
    with TestClient(create_app(Settings(environment="production"), fixture.gateway)) as client:
        for path in ("/docs", "/openapi.json", "/redoc"):
            assert client.get(path).status_code == 404
        assert client.get("/health").status_code == 200


def test_public_errors_are_stable(client):
    assert client.get("/api/v1/products").json() == {"error": {"code": "not_found", "message": "Resource not found."}}
    response = client.post("/health")
    assert response.status_code == 405
    assert response.headers["allow"] == "GET"
    assert response.json()["error"]["code"] == "method_not_allowed"


def test_no_product_or_write_endpoints(client, fixture):
    assert client.post("/api/v1/orders", json={"uid": "other"}).status_code == 404
    fixture.loader.assert_not_called()


def test_configuration_from_environment(monkeypatch):
    monkeypatch.setenv("SHOPEASE_FIREBASE_PROJECT_ID", "demo-shop-ease")
    monkeypatch.setenv("SHOPEASE_ENVIRONMENT", "production")
    monkeypatch.setenv("SHOPEASE_FIRESTORE_TIMEOUT_SECONDS", "3")
    settings = Settings()
    assert settings.firebase_project_id == "demo-shop-ease"
    assert not settings.docs_enabled
    assert settings.firestore_timeout_seconds == 3


@pytest.mark.parametrize("kwargs", [{"firebase_project_id": "bad/id"}, {"environment": "anything"}, {"firestore_timeout_seconds": 0}, {"firestore_timeout_seconds": 60}, {"firebase_http_timeout_seconds": -1}])
def test_invalid_config(kwargs):
    with pytest.raises(ValidationError):
        Settings(**kwargs)


def test_single_sdk_and_client_under_concurrent_requests(fixture):
    with ThreadPoolExecutor(max_workers=8) as pool:
        clients = list(pool.map(lambda _: fixture.gateway.firestore(), range(32)))
    assert all(x is clients[0] for x in clients)
    fixture.loader.assert_called_once()
    fixture.admin.initialize_app.assert_called_once()
    fixture.firestore.client.assert_called_once()
    assert FirestoreRepository(fixture.gateway).db is clients[0]
    assert FirestoreRepository(fixture.gateway).timeout == 4
    fixture.gateway.close()
    fixture.admin.delete_app.assert_called_once()


def test_lifespan_cleanup(fixture):
    with TestClient(create_app(fixture.settings, fixture.gateway)) as client:
        assert client.get("/ready").status_code == 200
    fixture.admin.delete_app.assert_called_once_with(fixture.admin.initialize_app.return_value)
    fixture.gateway.close()
    fixture.admin.delete_app.assert_called_once()


def test_generic_errors_do_not_expose_input(fixture):
    app = create_app(fixture.settings, fixture.gateway)
    @app.get('/test-only-validation')
    def validate(number: int):
        return number
    @app.get('/test-only-failure')
    def fail():
        raise RuntimeError('sensitive internal data')
    with TestClient(app, raise_server_exceptions=False) as client:
        response = client.get('/test-only-validation?number=private-data')
        assert response.status_code == 422
        assert 'private-data' not in response.text
        assert response.headers['cache-control'] == 'no-store'
        response = client.get('/test-only-failure')
        assert response.status_code == 500
        assert 'sensitive' not in response.text
        assert response.headers['cache-control'] == 'no-store'
