"""请求字段与 JSON 解析校验。"""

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

CATEGORIES = ["教材图书", "数码电子", "生活用品", "运动户外", "服饰鞋包", "其他"]
CONDITIONS = ["全新", "几乎全新", "轻微使用痕迹", "明显使用痕迹"]
CAMPUSES = ["鼓楼校区", "仙林校区", "苏州校区"]
REPORT_REASONS = ["虚假信息", "违禁物品", "价格欺诈", "恶意骚扰", "其他"]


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


def _validate_value(value: Any) -> int:
    if not isinstance(value, Decimal):
        raise invalid_request("value 必须是 0 至 1000000 的整数金额")
    if not value.is_finite():
        raise invalid_request("value 必须是有限数字")
    if value < ZERO or value > MAX_VALUE:
        raise invalid_request("value 超出 0 至 1000000 的范围")
    if value != value.to_integral_value():
        raise invalid_request("value 必须是整数金额（单位：分）")
    return int(value)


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
    return _validate_value(data.get("value"))


def _text_field(data: dict[str, Any], key: str, minimum: int, maximum: int) -> str:
    value = data.get(key)
    if not _scalar_text(value, minimum, maximum):
        raise invalid_request(f"{key} 长度须为 {minimum} 至 {maximum} 个字符")
    if _CONTROL_RE.search(value) and value not in ("",):
        raise invalid_request(f"{key} 不能包含控制字符")
    return value


def parse_product_create(raw: bytes) -> dict[str, Any]:
    data = _require_object(parse_json(raw))
    allowed = {"title", "description", "value", "category", "condition", "campus", "action"}
    required = {"title", "value", "category", "condition", "campus"}
    _check_keys(data, required, allowed)
    title = _text_field(data, "title", 1, 80).strip()
    if not title:
        raise invalid_request("title 不能为空")
    description = data.get("description", "")
    if not _scalar_text(description, 0, 1000):
        raise invalid_request("description 最多 1000 个字符")
    value = _validate_value(data.get("value"))
    category = data.get("category")
    if not isinstance(category, str) or category not in CATEGORIES:
        raise invalid_request("category 不在支持的商品分类中")
    condition = data.get("condition")
    if not isinstance(condition, str) or condition not in CONDITIONS:
        raise invalid_request("condition 取值不符合约定")
    campus = data.get("campus")
    if not isinstance(campus, str) or campus not in CAMPUSES:
        raise invalid_request("campus 取值不符合约定")
    action = data.get("action", "submit")
    if action not in ("draft", "submit"):
        raise invalid_request("action 只能为 draft 或 submit")
    return {
        "title": title,
        "description": description,
        "value": value,
        "category": category,
        "condition": condition,
        "campus": campus,
        "action": action,
    }


def parse_product_update(raw: bytes) -> dict[str, Any]:
    data = _require_object(parse_json(raw))
    allowed = {"title", "description", "value", "category", "condition", "campus"}
    if not data:
        raise invalid_request("至少需要提交一个修改字段")
    unknown = set(data) - allowed
    if unknown:
        raise invalid_request("包含未声明字段")
    result: dict[str, Any] = {}
    if "title" in data:
        title = _text_field(data, "title", 1, 80).strip()
        if not title:
            raise invalid_request("title 不能为空")
        result["title"] = title
    if "description" in data:
        description = data.get("description")
        if not _scalar_text(description, 0, 1000):
            raise invalid_request("description 最多 1000 个字符")
        result["description"] = description
    if "value" in data:
        result["value"] = _validate_value(data.get("value"))
    if "category" in data:
        category = data.get("category")
        if not isinstance(category, str) or category not in CATEGORIES:
            raise invalid_request("category 不在支持的商品分类中")
        result["category"] = category
    if "condition" in data:
        condition = data.get("condition")
        if not isinstance(condition, str) or condition not in CONDITIONS:
            raise invalid_request("condition 取值不符合约定")
        result["condition"] = condition
    if "campus" in data:
        campus = data.get("campus")
        if not isinstance(campus, str) or campus not in CAMPUSES:
            raise invalid_request("campus 取值不符合约定")
        result["campus"] = campus
    return result


def parse_reservation_create(raw: bytes) -> str:
    data = _require_object(parse_json(raw))
    _check_keys(data, set(), {"note"})
    note = data.get("note", "")
    if not isinstance(note, str) or not _scalar_text(note, 0, 200):
        raise invalid_request("note 最多 200 个字符")
    return note.strip()


def parse_action_reason(raw: bytes, allowed_keys: set[str], required_keys: set[str] | None = None,
                        max_len: int = 200) -> dict[str, str]:
    data = _require_object(parse_json(raw))
    required = required_keys or set()
    _check_keys(data, required, allowed_keys)
    result: dict[str, str] = {}
    for key in allowed_keys:
        if key in data:
            value = data[key]
            if not isinstance(value, str) or not _scalar_text(value, 0, max_len):
                raise invalid_request(f"{key} 格式不符合约定")
            result[key] = value.strip()
    return result


def parse_review_decision(raw: bytes) -> dict[str, str]:
    data = _require_object(parse_json(raw))
    _check_keys(data, {"decision"}, {"decision", "reason"})
    decision = data.get("decision")
    if decision not in ("approve", "reject"):
        raise invalid_request("decision 只能为 approve 或 reject")
    reason = data.get("reason", "")
    if not isinstance(reason, str) or not _scalar_text(reason, 0, 200):
        raise invalid_request("reason 格式不符合约定")
    reason = reason.strip()
    if decision == "reject" and not reason:
        raise invalid_request("驳回商品必须填写理由")
    return {"decision": decision, "reason": reason}


def parse_report_create(raw: bytes) -> dict[str, str]:
    data = _require_object(parse_json(raw))
    _check_keys(data, {"reason"}, {"reason", "detail"})
    reason = data.get("reason")
    if not isinstance(reason, str) or reason not in REPORT_REASONS:
        raise invalid_request("举报原因不在支持列表中")
    detail = data.get("detail", "")
    if not isinstance(detail, str) or not _scalar_text(detail, 0, 500):
        raise invalid_request("detail 最多 500 个字符")
    return {"reason": reason, "detail": detail.strip()}


def parse_report_handle(raw: bytes) -> dict[str, str]:
    data = _require_object(parse_json(raw))
    _check_keys(data, {"action"}, {"action", "note"})
    action = data.get("action")
    if action not in ("dismiss", "violation"):
        raise invalid_request("action 只能为 dismiss 或 violation")
    note = data.get("note", "")
    if not isinstance(note, str) or not _scalar_text(note, 0, 200):
        raise invalid_request("note 最多 200 个字符")
    return {"action": action, "note": note.strip()}
