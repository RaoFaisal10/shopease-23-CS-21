from app.models.common import IdentityResponse
from app.security.auth import Principal


def get_identity(principal: Principal) -> IdentityResponse:
    return IdentityResponse(uid=principal.uid)
