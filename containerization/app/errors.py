"""统一的业务/API 错误类型。"""

from __future__ import annotations


class ApiError(Exception):
    """携带 HTTP 状态码、机器码、消息与可选响应头的约定错误。"""

    def __init__(self, status: int, code: str, message: str, headers: dict[str, str] | None = None):
        super().__init__(message)
        self.status = status
        self.code = code
        self.message = message
        self.headers = headers or {}


def unauthenticated(message: str = "缺少或无效的登录令牌") -> ApiError:
    return ApiError(401, "UNAUTHENTICATED", message, {"WWW-Authenticate": "Bearer"})


def forbidden(message: str = "当前账号无权执行该操作") -> ApiError:
    return ApiError(403, "FORBIDDEN", message)


def invalid_request(message: str) -> ApiError:
    return ApiError(422, "INVALID_REQUEST", message)


def invalid_json(message: str = "请求正文不是合法的 UTF-8 JSON 对象") -> ApiError:
    return ApiError(400, "INVALID_JSON", message)


def not_found(message: str = "目标不存在") -> ApiError:
    return ApiError(404, "NOT_FOUND", message)


def unsupported_media_type(message: str = "请求正文须为 UTF-8 application/json") -> ApiError:
    return ApiError(415, "UNSUPPORTED_MEDIA_TYPE", message)
