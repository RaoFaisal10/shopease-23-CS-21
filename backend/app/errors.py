"""Stable public error contracts; never expose upstream exception text."""
from fastapi import Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from starlette.exceptions import HTTPException


class ApiError(Exception):
    def __init__(self, status: int, code: str, message: str, headers: dict[str, str] | None = None):
        self.status, self.code, self.message, self.headers = status, code, message, headers
        super().__init__(code)


def unauthorized() -> ApiError:
    return ApiError(401, "unauthenticated", "A valid Firebase ID token is required.", {"WWW-Authenticate": "Bearer"})


def unavailable() -> ApiError:
    return ApiError(503, "dependency_unavailable", "A required service is temporarily unavailable.")


def response(status: int, code: str, message: str, headers=None):
    safe_headers = {"Cache-Control": "no-store", "X-Content-Type-Options": "nosniff"}
    safe_headers.update(headers or {})
    return JSONResponse(status_code=status, content={"error": {"code": code, "message": message}}, headers=safe_headers)


async def api_error_handler(request: Request, exc: ApiError):
    return response(exc.status, exc.code, exc.message, exc.headers)


async def validation_error_handler(request: Request, exc: RequestValidationError):
    return response(422, "invalid_request", "Request validation failed.")


async def http_error_handler(request: Request, exc: HTTPException):
    messages = {404: ("not_found", "Resource not found."), 405: ("method_not_allowed", "Method not allowed.")}
    code, message = messages.get(exc.status_code, ("http_error", "Request failed."))
    return response(exc.status_code, code, message, exc.headers)


async def unexpected_error_handler(request: Request, exc: Exception):
    return response(500, "internal_error", "An unexpected error occurred.")
