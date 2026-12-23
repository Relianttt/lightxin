#!/usr/bin/env python3
"""实习签到定位与提交参考实现。

只包含地址候选合并、官方签到点吸附和签到表单构造逻辑。
真实服务地址、账号、密码和 Token 必须由宿主应用注入。
"""

from __future__ import annotations

import json
import math
import sys
from dataclasses import dataclass
from typing import Any, Callable, Mapping, Sequence
from urllib.parse import urlencode
from urllib.request import Request, urlopen


QUERY_ENDPOINT = "signMobile/querySignAdress.do"
SAVE_ENDPOINT = "signMobile/saveSign.do"
FORM_HEADERS = {
    "Content-Type": "application/x-www-form-urlencoded",
    "Accept": "application/json, text/plain, */*",
    "User-Agent": "lightxin-internship-reference/1.0",
}


@dataclass(frozen=True)
class AuthContext:
    access_token: str
    user_code: str
    user_name: str
    user_type: str = "1"


@dataclass(frozen=True)
class OfficialPoint:
    latitude: float
    longitude: float
    radius: float


@dataclass(frozen=True)
class AddressCandidate:
    name: str
    address: str
    latitude: float
    longitude: float
    radius: float = 200.0
    source: str = "map"


@dataclass(frozen=True)
class CheckinPlan:
    latitude: float
    longitude: float
    address_name: str
    snapped: bool
    distance_to_official_m: float | None
    official_point: OfficialPoint | None


PostForm = Callable[[str, Mapping[str, Any], float], dict[str, Any]]


def haversine_meters(
    lat1: float,
    lon1: float,
    lat2: float,
    lon2: float,
) -> float:
    """返回两组经纬度之间的 Haversine 球面距离，单位为米。"""
    earth_radius = 6371000.0
    phi1 = math.radians(float(lat1))
    phi2 = math.radians(float(lat2))
    delta_phi = math.radians(float(lat2) - float(lat1))
    delta_lambda = math.radians(float(lon2) - float(lon1))
    value = (
        math.sin(delta_phi / 2.0) ** 2
        + math.cos(phi1) * math.cos(phi2) * math.sin(delta_lambda / 2.0) ** 2
    )
    return earth_radius * 2.0 * math.asin(min(1.0, math.sqrt(value)))


def parse_official_points(payload: Mapping[str, Any]) -> list[OfficialPoint]:
    """从 querySignAdress.do 响应中解析签到点，忽略坏元素。"""
    if not isinstance(payload, Mapping) or not payload.get("flag"):
        return []
    data = payload.get("data") or {}
    if not isinstance(data, Mapping):
        return []
    try:
        radius = float(data.get("range") or 100)
    except (TypeError, ValueError):
        radius = 100.0
    points: list[OfficialPoint] = []
    for raw in data.get("address") or []:
        parts = str(raw).split(",")
        if len(parts) < 2:
            continue
        try:
            latitude = float(parts[0])
            longitude = float(parts[1])
        except (TypeError, ValueError):
            continue
        points.append(OfficialPoint(latitude, longitude, radius))
    return points


def candidate_from_official(
    point: OfficialPoint,
    name: str,
    address: str = "",
) -> AddressCandidate:
    """把官方签到点转换为统一地址候选。"""
    return AddressCandidate(
        name=name,
        address=address or name,
        latitude=point.latitude,
        longitude=point.longitude,
        radius=point.radius,
        source="official",
    )


def _keyword_score(candidate: AddressCandidate, keyword: str) -> int:
    name = candidate.name.lower()
    address = candidate.address.lower()
    if keyword in name:
        return 0
    if keyword in address:
        return 1
    return 2


def merge_candidates(
    keyword: str,
    official_items: Sequence[AddressCandidate],
    map_items: Sequence[AddressCandidate],
    limit: int = 8,
) -> list[AddressCandidate]:
    """合并官方与地图候选，按四位小数坐标去重并保持官方优先。"""
    normalized_keyword = (keyword or "").strip()
    if not normalized_keyword:
        return list(official_items[:limit])
    combined = list(official_items) + list(map_items)
    seen: set[tuple[float, float]] = set()
    merged: list[AddressCandidate] = []
    for item in combined:
        coordinate = (round(item.latitude, 4), round(item.longitude, 4))
        if coordinate in seen:
            continue
        seen.add(coordinate)
        merged.append(item)
    needle = normalized_keyword.lower()
    merged.sort(
        key=lambda item: (
            0 if item.source == "official" else 1,
            _keyword_score(item, needle),
        )
    )
    return merged[:limit]


def _format_coordinate(value: float) -> str:
    text = f"{float(value):.8f}".rstrip("0").rstrip(".")
    return "0" if text in {"", "-0"} else text


def plan_checkin(
    candidate: AddressCandidate,
    official_point: OfficialPoint | None,
    tolerance_ratio: float = 1.2,
) -> tuple[float, float, bool, float | None]:
    """计算最终提交坐标。

    候选位于官方点有效范围乘容差比例以内时，坐标吸附到官方点；
    否则保留候选原坐标。没有官方点时不做吸附。
    """
    latitude = float(candidate.latitude)
    longitude = float(candidate.longitude)
    if official_point is None:
        return latitude, longitude, False, None
    distance = haversine_meters(
        latitude,
        longitude,
        official_point.latitude,
        official_point.longitude,
    )
    radius = official_point.radius or 1000.0
    threshold = radius * max(0.5, tolerance_ratio)
    if distance <= threshold:
        return (
            official_point.latitude,
            official_point.longitude,
            True,
            distance,
        )
    return latitude, longitude, False, distance


def plan_from_first_official(
    candidate: AddressCandidate,
    official_points: Sequence[OfficialPoint],
    tolerance_ratio: float = 1.2,
) -> tuple[float, float, bool, float | None]:
    """按现有客户端行为，只使用第一个官方签到点。"""
    official_point = official_points[0] if official_points else None
    return plan_checkin(candidate, official_point, tolerance_ratio)


def common_auth_fields(auth: AuthContext) -> dict[str, str]:
    return {
        "userCode": auth.user_code,
        "_userCode": auth.user_code,
        "access_token": auth.access_token,
        "_userType": auth.user_type,
        "userId": auth.user_code,
        "_userName": auth.user_name,
    }


def build_save_sign_fields(
    auth: AuthContext,
    latitude: float,
    longitude: float,
    address_name: str,
    sign_status: str = "",
    explain: str = "",
    sign_password: str = "",
    sign_date: str | None = None,
    doc: str = "",
) -> dict[str, str]:
    fields = common_auth_fields(auth)
    fields.update(
        {
            "signAddress": (
                f"{_format_coordinate(latitude)},"
                f"{_format_coordinate(longitude)}"
            ),
            "signAddressName": address_name or "",
            "signStatus": sign_status or "",
            "explain": explain or "",
            "password": sign_password or "",
        }
    )
    if sign_date:
        fields["signDate"] = sign_date
    if doc:
        fields["doc"] = doc
    return fields


def post_form(
    url: str,
    fields: Mapping[str, Any],
    timeout: float,
) -> dict[str, Any]:
    body = urlencode(fields).encode("utf-8")
    request = Request(url, data=body, headers=FORM_HEADERS, method="POST")
    with urlopen(request, timeout=timeout) as response:
        text = response.read().decode("utf-8")
    result = json.loads(text)
    return result if isinstance(result, dict) else {"flag": False, "msg": "bad response"}


class InternshipCheckinReference:
    """不保存任何服务地址或凭据的最小学签客户端。"""

    def __init__(self, ims_base: str, sender: PostForm = post_form) -> None:
        normalized = (ims_base or "").strip().rstrip("/")
        if not normalized:
            raise ValueError("ims_base 必须由宿主应用注入")
        self._ims_base = normalized
        self._sender = sender

    def query_sign_addresses(
        self,
        auth: AuthContext,
        timeout: float = 12.0,
    ) -> dict[str, Any]:
        try:
            return self._sender(
                f"{self._ims_base}/{QUERY_ENDPOINT}",
                common_auth_fields(auth),
                timeout,
            )
        except Exception as exc:
            return {"flag": False, "msg": str(exc)}

    def submit_sign(
        self,
        auth: AuthContext,
        latitude: float,
        longitude: float,
        address_name: str,
        sign_status: str = "",
        explain: str = "",
        sign_password: str = "",
        sign_date: str | None = None,
        doc: str = "",
        timeout: float = 20.0,
    ) -> dict[str, Any]:
        fields = build_save_sign_fields(
            auth=auth,
            latitude=latitude,
            longitude=longitude,
            address_name=address_name,
            sign_status=sign_status,
            explain=explain,
            sign_password=sign_password,
            sign_date=sign_date,
            doc=doc,
        )
        return self._sender(
            f"{self._ims_base}/{SAVE_ENDPOINT}",
            fields,
            timeout,
        )

    def submit_candidate(
        self,
        auth: AuthContext,
        candidate: AddressCandidate,
        official_points: Sequence[OfficialPoint] | None = None,
        tolerance_ratio: float = 1.2,
        sign_status: str = "",
        explain: str = "",
        sign_password: str = "",
        sign_date: str | None = None,
        doc: str = "",
    ) -> tuple[CheckinPlan, dict[str, Any]]:
        points = list(official_points or [])
        if official_points is None:
            payload = self.query_sign_addresses(auth)
            points = parse_official_points(payload)
        official_point = points[0] if points else None
        latitude, longitude, snapped, distance = plan_checkin(
            candidate,
            official_point,
            tolerance_ratio,
        )
        plan = CheckinPlan(
            latitude=latitude,
            longitude=longitude,
            address_name=candidate.address or candidate.name,
            snapped=snapped,
            distance_to_official_m=distance,
            official_point=official_point,
        )
        result = self.submit_sign(
            auth=auth,
            latitude=plan.latitude,
            longitude=plan.longitude,
            address_name=plan.address_name,
            sign_status=sign_status,
            explain=explain,
            sign_password=sign_password,
            sign_date=sign_date,
            doc=doc,
        )
        return plan, result


def _self_test() -> None:
    payload = {
        "flag": True,
        "data": {
            "address": ["30.123456,120.123456", "invalid"],
            "range": "150",
        },
    }
    points = parse_official_points(payload)
    assert points == [OfficialPoint(30.123456, 120.123456, 150.0)]

    official = candidate_from_official(points[0], "官方签到点", "合成地址")
    near = AddressCandidate(
        name="附近地址",
        address="合成地址 A",
        latitude=30.1236,
        longitude=120.1236,
    )
    far = AddressCandidate(
        name="远处地址",
        address="合成地址 B",
        latitude=31.0,
        longitude=121.0,
    )
    duplicate_map = AddressCandidate(
        name="重复地址",
        address="合成地址 A",
        latitude=30.123456,
        longitude=120.123456,
    )

    near_plan = plan_checkin(near, points[0])
    far_plan = plan_checkin(far, points[0])
    assert near_plan[0:3] == (30.123456, 120.123456, True)
    assert far_plan[0:3] == (31.0, 121.0, False)

    merged = merge_candidates("地址", [official], [duplicate_map, near, far])
    assert merged[0].source == "official"
    assert len(merged) == 3
    assert merged[1].name == "附近地址"

    auth = AuthContext(
        access_token="<token>",
        user_code="<user-code>",
        user_name="<user-name>",
    )
    fields = build_save_sign_fields(
        auth,
        30.123456,
        120.123456,
        "合成地址 A",
    )
    assert fields["signAddress"] == "30.123456,120.123456"
    assert fields["password"] == ""
    assert fields["userCode"] == fields["_userCode"] == fields["userId"]
    assert abs(haversine_meters(30.0, 120.0, 31.0, 120.0) - 111195.08) < 2.0

    sender: PostForm = lambda url, sent_fields, timeout: {
        "flag": True,
        "url": url,
        "fields": dict(sent_fields),
    }
    client = InternshipCheckinReference("${IMS_BASE}", sender)
    plan, result = client.submit_candidate(auth, near, points)
    assert plan.snapped
    assert result["flag"] is True
    assert result["fields"]["signAddress"] == "30.123456,120.123456"


if __name__ == "__main__":
    if "--self-test" in sys.argv:
        _self_test()
        print("self-test: ok")
    else:
        print("Reference module: import it from your adapter or run --self-test")
