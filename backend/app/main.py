from contextlib import asynccontextmanager
from typing import Annotated
from fastapi import Depends, FastAPI, Request
from fastapi.exceptions import RequestValidationError
from starlette.exceptions import HTTPException
from app.api.v1.router import router
from app.config import Settings
from app.database.firebase import FirebaseGateway
from app.errors import ApiError, api_error_handler, validation_error_handler, http_error_handler, unexpected_error_handler
from app.models.common import ErrorResponse, HealthResponse, ReadyResponse
from app.security.auth import get_gateway


def create_app(settings: Settings | None = None, gateway: FirebaseGateway | None = None) -> FastAPI:
    settings = settings if settings is not None else Settings()
    firebase = gateway if gateway is not None else FirebaseGateway(settings)

    @asynccontextmanager
    async def lifespan(app: FastAPI):
        try:
            yield
        finally:
            firebase.close()

    app = FastAPI(title="ShopEase REST API", version="0.7.0", description="Phase 07 foundation. Business endpoints arrive in Phases 08–10.",
                  docs_url="/docs" if settings.docs_enabled else None,
                  redoc_url=None, openapi_url="/openapi.json" if settings.docs_enabled else None,
                  lifespan=lifespan, debug=False)
    app.state.firebase = firebase
    app.add_exception_handler(ApiError, api_error_handler)
    app.add_exception_handler(RequestValidationError, validation_error_handler)
    app.add_exception_handler(HTTPException, http_error_handler)
    app.add_exception_handler(Exception, unexpected_error_handler)

    @app.middleware("http")
    async def prevent_private_caching(request: Request, call_next):
        response = await call_next(request)
        response.headers["Cache-Control"] = "no-store"
        response.headers["X-Content-Type-Options"] = "nosniff"
        return response

    @app.get("/health", response_model=HealthResponse, tags=["Health"])
    def health():
        """Liveness only; no Firebase or network access."""
        return HealthResponse()

    @app.get("/ready", response_model=ReadyResponse, tags=["Health"], responses={503: {"model": ErrorResponse}})
    def ready(db: Annotated[FirebaseGateway, Depends(get_gateway)]):
        """Read-only Firestore connectivity check (one bounded query)."""
        db.check_ready()
        return ReadyResponse()

    app.include_router(router)
    return app


app = create_app()
