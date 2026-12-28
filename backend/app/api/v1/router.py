from typing import Annotated
from fastapi import APIRouter, Depends
from app.models.common import ErrorResponse, IdentityResponse
from app.security.auth import Principal, require_user
from app.services.identity import get_identity

router = APIRouter(prefix="/api/v1")


@router.get("/auth/me", response_model=IdentityResponse, tags=["Authentication"], responses={401: {"model": ErrorResponse}, 503: {"model": ErrorResponse}})
def identity(principal: Annotated[Principal, Depends(require_user)]):
    """Verify a Firebase client ID token and return its authenticated UID."""
    return get_identity(principal)
