#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""集合助手版后端 · 真实 HTTP 并发回归脚本（对应润琪缺陷 DEF-03 / DEF-04 及同类加固）。

用法：
    python scripts/verify_meeting_concurrency.py [baseUrl]
    baseUrl 默认 http://127.0.0.1:8080

要求：
    - 后端以 local/test profile 启动（/api/dev/token 可用）；
    - 数据库已导入 sql/collection-assistant.sql + sql/local-seed-meeting.sql；
    - 账号 1/2/3/7 为种子里的已认证用户。

覆盖：
    1. 最后一席并发加入（容量 2）→ 一个 201、一个 409 PARTY_FULL，成员数=2；
    2. 首次并发置顶 10 次 → 全部 200、置顶只有一条；
    3. 并发添加同一候选窗口 → 全部 201、窗口只有一条；
    4. 同一食堂并发发起 4 个饭局 → 全部 201、集合牌编号不重复。
"""
import json
import sys
import threading
import urllib.error
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timedelta, timezone

BASE = (sys.argv[1] if len(sys.argv) > 1 else "http://127.0.0.1:8080").rstrip("/")
FAILS = []


def call(method, path, token=None, body=None):
    """发一个 HTTP 请求，返回 (状态码, JSON)。4xx/5xx 不抛异常，方便断言错误码。"""
    data = json.dumps(body, ensure_ascii=False).encode("utf-8") if body is not None else None
    headers = {}
    if body is not None:
        headers["Content-Type"] = "application/json; charset=utf-8"
    if token:
        headers["Authorization"] = "Bearer " + token
    req = urllib.request.Request(BASE + path, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=20) as resp:
            text = resp.read().decode("utf-8")
            return resp.status, (json.loads(text) if text else {})
    except urllib.error.HTTPError as e:
        text = e.read().decode("utf-8")
        try:
            return e.code, json.loads(text)
        except Exception:
            return e.code, {"raw": text}


def token_of(user_id):
    status, body = call("GET", "/api/dev/token?userId=%d" % user_id)
    if status != 200 or body.get("code") != "OK":
        raise RuntimeError("获取用户 %d token 失败: %s %s" % (user_id, status, body))
    return body["data"]["token"]


def check(cond, msg):
    if cond:
        print("  PASS", msg)
    else:
        print("  FAIL", msg)
        FAILS.append(msg)


def party_body(title, capacity):
    meal = (datetime.now(timezone(timedelta(hours=8))) + timedelta(hours=2)).strftime("%Y-%m-%dT%H:%M:%S+08:00")
    return {
        "title": title, "mealTime": meal, "canteenId": "101", "stallId": "201",
        "capacity": capacity, "remark": "并发验证", "signFoodCode": "leg",
        "point": {"floorLabel": "三楼", "anchorKind": "STALL", "anchorId": "201",
                  "directionCode": "LEFT", "distanceCode": "M5"},
    }


def create_party(token, title, capacity):
    status, body = call("POST", "/api/parties", token, party_body(title, capacity))
    if status != 201:
        raise RuntimeError("发起饭局失败: %s %s" % (status, body))
    return body["data"]["partyId"], body["data"].get("sign", {}).get("no")


def cancel_party(token, party_id):
    status, body = call("POST", "/api/parties/%s/cancel" % party_id, token)
    if status not in (200, 409):
        print("  [清理提示] 取消饭局 %s 返回 %s %s" % (party_id, status, body))


def concurrently(func, n):
    """让 n 个线程尽量同时起跑，返回各自结果。"""
    barrier = threading.Barrier(n)

    def job(i):
        barrier.wait()
        return func(i)

    with ThreadPoolExecutor(max_workers=n) as pool:
        return list(pool.map(job, range(n)))


def test_last_seat(tokens):
    print("[1/4] 最后一席并发加入（DEF-03）")
    owner = tokens["1"]
    party_id, _ = create_party(owner, "并发最后一席", 2)
    results = concurrently(lambda i: call("POST", "/api/parties/%s/members" % party_id,
                                          tokens["2"] if i == 0 else tokens["3"], {}), 2)
    statuses = sorted(r[0] for r in results)
    check(statuses == [201, 409], "并发结果应为 [201, 409]，实际 %s" % statuses)
    conflict = [r[1] for r in results if r[0] == 409]
    check(len(conflict) == 1 and conflict[0].get("code") == "PARTY_FULL",
          "冲突请求应返回 PARTY_FULL，实际 %s" % (conflict[0].get("code") if conflict else None))
    _, detail = call("GET", "/api/parties/%s" % party_id, owner)
    data = detail.get("data") or {}
    check(data.get("memberCount") == 2, "详情 memberCount 应为 2，实际 %s" % data.get("memberCount"))
    check(data.get("status") == "FULL", "详情 status 应为 FULL，实际 %s" % data.get("status"))
    cancel_party(owner, party_id)


def test_first_pin(tokens):
    print("[2/4] 首次并发置顶（DEF-04）")
    owner = tokens["1"]
    party_id, _ = create_party(owner, "并发首次置顶", 4)

    def send_location(client_msg_id, anchor_id):
        return call("POST", "/api/parties/%s/messages" % party_id, owner, {
            "clientMsgId": client_msg_id, "messageKind": "LOCATION",
            "location": {"floorLabel": "三楼", "anchorKind": "STALL", "anchorId": anchor_id,
                         "directionCode": "LEFT", "distanceCode": "M5"},
        })

    s1, b1 = send_location("conc-ploc-1", "201")
    s2, b2 = send_location("conc-ploc-2", "202")
    if s1 != 201 or s2 != 201:
        check(False, "发送位置消息失败: %s %s / %s %s" % (s1, b1, s2, b2))
        cancel_party(owner, party_id)
        return
    seq1 = b1["data"]["seq"]
    seq2 = b2["data"]["seq"]
    results = concurrently(lambda i: call("PUT", "/api/parties/%s/seat-pin" % party_id,
                                          owner, {"messageSeq": seq1 if i % 2 == 0 else seq2}), 10)
    bad = [(s, b) for s, b in results if s != 200]
    check(not bad, "10 次并发置顶应全部 200，实际失败 %s" % bad[:2])
    _, detail = call("GET", "/api/parties/%s" % party_id, owner)
    pin = (detail.get("data") or {}).get("pin")
    check(pin is not None and pin.get("messageSeq") in (str(seq1), str(seq2)),
          "详情应返回一条有效置顶，实际 %s" % (pin.get("messageSeq") if pin else None))
    cancel_party(owner, party_id)


def test_add_window(tokens):
    print("[3/4] 并发添加同一候选窗口")
    owner = tokens["1"]
    party_id, _ = create_party(owner, "并发添加窗口", 4)
    user_ids = ["1", "2", "3", "7", "1", "2"]
    results = concurrently(lambda i: call("POST", "/api/parties/%s/windows" % party_id,
                                          tokens[user_ids[i]], {"stallId": "202"}), len(user_ids))
    bad = [(s, b) for s, b in results if s != 201]
    check(not bad, "并发重复添加窗口应全部 201，实际 %s" % bad[:2])
    _, windows = call("GET", "/api/parties/%s/windows" % party_id, owner)
    stall_ids = [w.get("stallId") for w in (windows.get("data") or [])]
    check(stall_ids.count("202") == 1, "窗口 202 只应出现一次，实际 %s" % stall_ids)
    cancel_party(owner, party_id)


def test_create(tokens):
    print("[4/4] 同食堂并发发起饭局（集合牌不重）")
    user_ids = ["1", "2", "3", "7"]
    titles = ["并发发牌A", "并发发牌B", "并发发牌C", "并发发牌D"]
    results = concurrently(lambda i: call("POST", "/api/parties", tokens[user_ids[i]],
                                          party_body(titles[i], 2)), len(user_ids))
    bad = [(s, b) for s, b in results if s != 201]
    check(not bad, "并发发起应全部 201，实际 %s" % bad[:2])
    created = []
    for status, body in results:
        if status == 201:
            created.append((body["data"]["partyId"], body["data"]["sign"]["no"]))
    signs = [s for _, s in created]
    check(len(created) == 4 and len(set(signs)) == 4, "4 个集合牌编号应互不相同，实际 %s" % signs)
    # 按创建人取消（谁创建的谁取消）
    owners = {body["data"]["partyId"]: tokens[user_ids[i]] for i, (status, body) in enumerate(results) if status == 201}
    for party_id, _ in created:
        cancel_party(owners[party_id], party_id)


def main():
    print("BASE =", BASE)
    tokens = {"1": token_of(1), "2": token_of(2), "3": token_of(3), "7": token_of(7)}
    test_last_seat(tokens)
    test_first_pin(tokens)
    test_add_window(tokens)
    test_create(tokens)
    print("\n=== 汇总 ===")
    if FAILS:
        print("失败 %d 项：" % len(FAILS))
        for f in FAILS:
            print(" -", f)
        sys.exit(1)
    print("全部通过")


if __name__ == "__main__":
    main()
