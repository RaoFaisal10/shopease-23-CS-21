"""FastAPI bearer dependency used by all future private business routes."""
from dataclasses import dataclass
from typing import Annotated
from fastapi import Depends, Request
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from app.database.firebase import FirebaseGateway
from app.errors import unauthorized


@dataclass(frozen=True)
class Principal:
    uid: str


def get_gateway(request: Request) -> FirebaseGateway:
    return request.app.state.firebase


bearer = HTTPBearer(auto_error=False, scheme_name="FirebaseIDToken", description="Firebase client ID token (not a custom token or API key).")


def require_user(credentials: Annotated[HTTPAuthorizationCredentials | None, Depends(bearer)], gateway: Annotated[FirebaseGateway, Depends(get_gateway)]) -> Principal:
    if credentials is None or credentials.scheme.lower() != "bearer":
        raise unauthorized()
    token = credentials.credentials
    if not token or len(token) > 8192 or any(c.isspace() for c in token) or token.count(".") != 2:
        raise unauthorized()
    return Principal(uid=gateway.verify_token(token))
