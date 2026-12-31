"""请求字段与 JSON 解析校验。

严格对应课程 API 约定：
- 损坏 JSON、重复对象字段 -> 400 INVALID_JSON
- 字段缺失、类型/格式/范围错误、未知字段 -> 422 INVALID_REQUEST
- 金额 value 按 JSON Schema integer 语义处理（990 与 990.0 等价），用 Decimal 精确判断。
"""

from __future__ import annotations

import json
import re
from decimal import Decimal
from typing import Any

from .errors import invalid_json, invalid_request

USERNAME_RE = re.compile(r"^[a-z][a-z0-9_.-]{2,31}$")
ACCOUNT_ID_RE = re.compile(r"^[A-Za-z0-9][A-Za-z0-9_-]{0,63}$")
ITEM_ID_RE = ACCOUNT_ID_RE
_CONTROL_RE = re.compile(r"[\x00-\x1f\x7f]")
_SURROGATE_RE = re.compile(r"[\ud800-\udfff]")

ZERO = Decimal(0)
MAX_VALUE = Decimal(1_000_000)


class DuplicateKeyError(ValueError):
    """JSON 对象中出现重复字段。"""


def _object_pairs_no_duplicates(pairs: list[tuple[str, Any]]) -> dict[str, Any]:
    result: dict[str, Any] = {}
    for key, value in pairs:
        if key in result:
            raise DuplicateKeyError(key)
        result[key] = value
    return result


def _reject_constant(token: str) -> Any:
    raise ValueError(f"非法 JSON 常量: {token}")


def _scalar_text(value: Any, minimum: int, maximum: int) -> bool:
    return (
        isinstance(value, str)
        and minimum <= len(value) <= maximum
        and not _SURROGATE_RE.search(value)
    )


def valid_username(value: Any) -> bool:
    return isinstance(value, str) and bool(USERNAME_RE.fullmatch(value))


def valid_password(value: Any) -> bool:
    # 按 Unicode 标量计数；孤立代理项不是合法标量。
    return _scalar_text(value, 8, 128)


def valid_display_name(value: Any) -> bool:
    if not _scalar_text(value, 1, 80):
        return False
    if not value.strip(" "):
        return False
    if _CONTROL_RE.search(value):
        return False
    return True


def valid_account_id(value: Any) -> bool:
    return isinstance(value, str) and bool(ACCOUNT_ID_RE.fullmatch(value))


def valid_item_id(value: Any) -> bool:
    return isinstance(value, str) and bool(ITEM_ID_RE.fullmatch(value))


def parse_json(raw: bytes) -> Any:
    """把原始字节解析为 JSON；重复字段、非法 UTF-8、NaN/Infinity 均视为损坏 JSON。"""
    try:
        text = raw.decode("utf-8", errors="strict")
    except UnicodeDecodeError as exc:
        raise invalid_json("请求正文不是合法的 UTF-8") from exc
    try:
        return json.loads(
            text,
            object_pairs_hook=_object_pairs_no_duplicates,
            parse_float=Decimal,
            parse_int=Decimal,
            parse_constant=_reject_constant,
        )
    except DuplicateKeyError as exc:
        raise invalid_json("请求正文包含重复字段") from exc
    except (ValueError, RecursionError) as exc:
        raise invalid_json() from exc


def _require_object(data: Any) -> dict[str, Any]:
    if not isinstance(data, dict):
        raise invalid_request("请求正文必须是 JSON 对象")
    return data


def _check_keys(data: dict[str, Any], required: set[str], allowed: set[str]) -> None:
    for key in required:
        if key not in data:
            raise invalid_request(f"缺少字段: {key}")
    unknown = set(data) - allowed
    if unknown:
        raise invalid_request("包含未声明字段")
    for key, value in data.items():
        if not isinstance(key, str):  # pragma: no cover - json 对象键总是 str
            raise invalid_request("字段名必须是字符串")


def parse_register(raw: bytes) -> dict[str, str | None]:
    data = _require_object(parse_json(raw))
    _check_keys(data, {"username", "password"}, {"username", "password", "displayName"})
    username = data.get("username")
    password = data.get("password")
    if not valid_username(username):
        raise invalid_request("用户名格式不符合约定")
    if not valid_password(password):
        raise invalid_request("密码长度须为 8 至 128 个 Unicode 标量")
    display_name: str | None = None
    if "displayName" in data:
        display_name = data["displayName"]
        if not valid_display_name(display_name):
            raise invalid_request("显示名不符合约定")
    return {"username": username, "password": password, "displayName": display_name}


def parse_login(raw: bytes) -> dict[str, str]:
    data = _require_object(parse_json(raw))
    _check_keys(data, {"username", "password"}, {"username", "password"})
    username = data.get("username")
    password = data.get("password")
    if not valid_username(username):
        raise invalid_request("用户名格式不符合约定")
    if not valid_password(password):
        raise invalid_request("密码长度须为 8 至 128 个 Unicode 标量")
    return {"username": username, "password": password}


def parse_access_update(raw: bytes, supported_roles: set[str]) -> dict[str, str]:
    data = _require_object(parse_json(raw))
    _check_keys(data, {"role", "status"}, {"role", "status"})
    role = data.get("role")
    status = data.get("status")
    if not isinstance(role, str) or not role or _SURROGATE_RE.search(role):
        raise invalid_request("role 必须是非空字符串")
    if role not in supported_roles:
        raise invalid_request("当前项目不支持该角色")
    if not isinstance(status, str) or status not in ("active", "disabled"):
        raise invalid_request("status 只能为 active 或 disabled")
    return {"role": role, "status": status}


def parse_item_input(raw: bytes) -> int:
    data = _require_object(parse_json(raw))
    _check_keys(data, {"value"}, {"value"})
    value = data.get("value")
    # json 数字已被解析为 Decimal；布尔、字符串、null 都不是 Decimal。
    if not isinstance(value, Decimal):
        raise invalid_request("value 必须是 0 至 1000000 的整数金额")
    if not value.is_finite():
        raise invalid_request("value 必须是有限数字")
    if value < ZERO or value > MAX_VALUE:
        raise invalid_request("value 超出 0 至 1000000 的范围")
    if value != value.to_integral_value():
        raise invalid_request("value 必须是整数金额（单位：分）")
    return int(value)
