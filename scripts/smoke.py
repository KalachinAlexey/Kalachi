"""Run the checkout and loyalty regression checks against an isolated instance."""

import concurrent.futures
import http.cookiejar
import json
import os
import random
import urllib.error
import urllib.request
import uuid


BASE = os.environ.get("KALACHI_URL", "http://127.0.0.1:8081").rstrip("/")


def key():
    return str(uuid.uuid4())


class Session:
    def __init__(self):
        self.http = urllib.request.build_opener(
            urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar())
        )
        self.csrf = None

    def send(self, path, method="GET", body=None, expected=200):
        if method != "GET" and self.csrf is None:
            self.csrf = self.send("/auth/csrf")
        headers = {"Accept": "application/json"}
        if method != "GET":
            headers[self.csrf["headerName"]] = self.csrf["token"]
        data = None if body is None else json.dumps(body).encode()
        if data is not None:
            headers["Content-Type"] = "application/json"
        request = urllib.request.Request(BASE + "/api" + path, data, headers, method=method)
        try:
            response = self.http.open(request, timeout=14)
        except urllib.error.HTTPError as error:
            response = error
        with response:
            raw = response.read()
            assert response.status in ((expected,) if isinstance(expected, int) else expected), (
                method,
                path,
                response.status,
                raw.decode(errors="replace"),
            )
            status = response.status
            result = json.loads(raw) if raw else None
        return (status, result) if isinstance(expected, tuple) else result


def staff(login="barista"):
    session = Session()
    session.send("/auth/staff", "POST", {
        "login": login,
        "password": os.environ.get(f"{login.upper()}_PASSWORD", f"{login}-demo"),
    })
    return session


def customer(name):
    session = Session()
    phone = "+7999" + "".join(random.choices("0123456789", k=7))
    challenge = session.send("/auth/code", "POST", {"phone": phone})
    assert challenge["registrationRequired"]
    request = {"phone": phone, "name": name, "code": challenge["code"]}
    session.send("/auth/verify", "POST", request)
    session.send("/auth/verify", "POST", request, expected=400)
    return session, phone


def draft(barista, phone=None, favorite_id=None):
    draft_id = key()
    guest = {}
    if phone is not None:
        result = barista.send("/staff/guests/phone", "POST", {"value": phone})
        assert result["phone"] == phone
        if favorite_id is not None:
            assert result["favoriteId"] == favorite_id
        guest.update(customerId=result["id"], favoriteId=result["favoriteId"])
    return draft_id, guest


def checkout(barista, draft_state, variant, qty=1, points=0):
    draft_id, guest = draft_state
    basket = {
        "lines": [{"variantId": variant["id"], "unitPrice": variant["price"], "quantity": qty}],
        "points": points,
        **guest,
    }
    path = f"/staff/orders/{draft_id}"
    quote = barista.send("/staff/orders/quote", "POST", basket)
    payload = {"basket": basket, "expectedTotal": quote["total"]}
    order = barista.send(path + "/checkout", "POST", payload)
    assert order["id"] == draft_id and "number" not in order
    assert order == barista.send(f"/staff/orders/{draft_id}")
    assert order["status"] == "CREATED" and order["closedAt"] is None and order["createdAt"]
    return order


def close(barista, order, status="ISSUED"):
    payload = {"status": status}
    path = f"/staff/orders/{order['id']}/close"
    result = barista.send(path, "POST", payload)
    assert result == barista.send(path, "POST", payload)
    assert result["status"] == status and result["closedAt"] and result["createdAt"] == order["createdAt"]
    return result


def run():
    guest, guest_phone = customer("Анна")
    returning_guest = Session()
    challenge = returning_guest.send("/auth/code", "POST", {"phone": guest_phone})
    assert not challenge["registrationRequired"]
    identity = returning_guest.send("/auth/verify", "POST", {"phone": guest_phone, "code": challenge["code"]})
    assert identity == guest.send("/auth/me")
    parallel_phone = "+7999" + "".join(random.choices("0123456789", k=7))
    code_sessions = (Session(), Session())
    with concurrent.futures.ThreadPoolExecutor() as pool:
        requests = [pool.submit(session.send, "/auth/code", "POST", {"phone": parallel_phone})
                    for session in code_sessions]
        codes = [request.result()["code"] for request in requests]
    current_session = code_sessions[0]
    current_code = current_session.send("/auth/code", "POST", {"phone": parallel_phone})["code"]
    current_request = {"phone": parallel_phone, "name": "Повторный вход", "code": current_code}
    code_sessions[1].send("/auth/verify", "POST", {**current_request, "code": codes[1]}, expected=400)
    wrong_code = "000001" if current_code == "000000" else "000000"
    for _ in range(6):
        current_session.send("/auth/verify", "POST", {**current_request, "code": wrong_code}, expected=400)
    too_long = current_session.send("/auth/verify", "POST", {**current_request, "name": "я" * 81}, expected=400)
    assert "80 символов" in too_long["detail"]
    current_session.send("/auth/verify", "POST", current_request)

    login_session = Session()
    for _ in range(13):
        login_session.send("/auth/staff", "POST", {"login": "barista", "password": "incorrect"}, expected=401)
    barista = staff()
    admin = staff("admin")
    another_register = staff()
    workplace = barista.send("/auth/me")
    assert workplace["role"] == "BARISTA" and workplace["id"] is None and workplace["storeId"]
    assert another_register.send("/auth/me") == workplace
    Session().send("/auth/staff", "POST", {
        "login": "legacy-test",
        "password": os.environ.get("BARISTA_PASSWORD", "barista-demo"),
    }, expected=401)
    barista.send("/staff/admin/menu", expected=403)
    guest.send("/staff/orders", expected=403)
    menu = barista.send("/staff/menu")
    drink = next(item for item in menu if item["name"] == "Капучино")
    medium = next(variant for variant in drink["variants"] if variant["size"] == "MEDIUM")

    shared_draft, _ = draft(barista)
    shared_path = f"/staff/orders/{shared_draft}"
    shared_basket = {"lines": [{"variantId": medium["id"], "unitPrice": medium["price"], "quantity": 1}],
                     "points": 0}
    assert another_register.send("/staff/orders/quote", "POST", shared_basket)["total"] == medium["price"]
    shared_quote = barista.send("/staff/orders/quote", "POST", shared_basket)
    shared_checkout = {"basket": shared_basket, "expectedTotal": shared_quote["total"]}
    with concurrent.futures.ThreadPoolExecutor() as pool:
        first = pool.submit(barista.send, shared_path + "/checkout", "POST", shared_checkout, (200, 409))
        second = pool.submit(another_register.send, shared_path + "/checkout", "POST", shared_checkout, (200, 409))
        accepted, rejected = sorted([first.result(), second.result()], key=lambda result: result[0])
    assert (accepted[0], rejected[0]) == (200, 409)
    assert "Заказ уже оформлен" in rejected[1]["detail"]
    shared_order = accepted[1]
    assert shared_order == another_register.send(f"/staff/orders/{shared_draft}")
    close(another_register, shared_order, "CANCELLED")
    index = another_register.send("/staff/orders/index")
    assert {"id": shared_draft, "createdAt": shared_order["createdAt"]} in index
    assert sum(entry["id"] == shared_draft for entry in index) == 1
    assert all(set(entry) == {"id", "createdAt"} for entry in index)

    card = guest.send("/customer/favorite", "PUT", {"id": drink["id"]})
    assert card["favorite"] == drink["name"] and card["balance"] == 0 and "phone" not in card
    favorite_draft = draft(barista, guest_phone, drink["id"])
    _, favorite_guest = favorite_draft
    favorite_basket = {**shared_basket, **favorite_guest}
    assert barista.send("/staff/orders/quote", "POST", favorite_basket)["discount"] == (medium["price"] + 5) // 10
    other_drink = next(item for item in menu if item["type"] == "DRINK" and item["id"] != drink["id"])
    guest.send("/customer/favorite", "PUT", {"id": other_drink["id"]})
    assert another_register.send("/staff/orders/quote", "POST", favorite_basket)["discount"] > 0
    _, new_guest = draft(barista, guest_phone, other_drink["id"])
    assert barista.send("/staff/orders/quote", "POST", {**shared_basket, **new_guest})["discount"] == 0
    order = checkout(barista, favorite_draft, medium, qty=5)
    assert order["total"] == medium["price"] * 5 - (medium["price"] * 5 + 5) // 10
    assert "guestName" not in order and "discount" not in order
    close(barista, order)
    card = guest.send("/customer/card")
    assert card["balance"] >= 5 and card["rewardProgress"] == 5 and card["rewardAvailable"]
    balance = card["balance"]

    phone_draft = draft(barista)
    _, phone_guest = phone_draft
    lookup = barista.send("/staff/guests/phone", "POST", {"value": guest_phone})
    assert lookup["id"] == guest.send("/auth/me")["id"]
    phone_guest.update(customerId=lookup["id"], favoriteId=lookup["favoriteId"])
    phone_order = checkout(barista, phone_draft, medium, points=3)
    assert guest.send("/customer/card")["balance"] == balance - 3
    close(barista, phone_order, "CANCELLED")
    assert guest.send("/customer/card")["balance"] == balance

    reward_draft = draft(barista, guest_phone)
    _, reward_guest = reward_draft
    reward = barista.send("/staff/rewards", "POST", {"customerId": reward_guest["customerId"]})
    barista.send("/staff/orders/quote", "POST",
                 {**shared_basket, **reward_guest, "rewardVariantId": medium["id"]}, expected=400)
    reward_guest["rewardVariantId"] = reward["variantId"]
    order = checkout(barista, reward_draft, medium, points=5)
    assert any(item["reward"] and item["unitPrice"] == 0 for item in order["items"])
    assert guest.send("/customer/card")["balance"] == balance - 5
    close(barista, order, "CANCELLED")
    restored = guest.send("/customer/card")
    assert restored["balance"] == balance and restored["rewardAvailable"]

    colleague = another_register
    left, right = draft(barista, guest_phone), draft(colleague, guest_phone)
    spend = guest.send("/customer/card")["balance"]
    basket = {"lines": [{"variantId": medium["id"], "unitPrice": medium["price"], "quantity": 2}],
              "points": spend}
    def prepare(session, draft_state):
        draft_id, guest = draft_state
        path = f"/staff/orders/{draft_id}"
        request = {**basket, **guest}
        quote = session.send("/staff/orders/quote", "POST", request)
        assert quote["points"] == spend
        return path, {"basket": request, "expectedTotal": quote["total"]}
    target_left, body_left = prepare(barista, left)
    target_right, body_right = prepare(colleague, right)
    with concurrent.futures.ThreadPoolExecutor() as pool:
        a = pool.submit(barista.send, target_left + "/checkout", "POST", body_left, (200, 409))
        b = pool.submit(colleague.send, target_right + "/checkout", "POST", body_right, (200, 409))
        results = [a.result(), b.result()]
    assert sorted(status for status, _ in results) == [200, 409]
    assert guest.send("/customer/card")["balance"] == 0
    winner = next(result for status, result in results if status == 200)

    with concurrent.futures.ThreadPoolExecutor() as pool:
        url = f"/staff/orders/{winner['id']}/close"
        a = pool.submit(barista.send, url, "POST", {"status": "ISSUED"}, (200, 409))
        b = pool.submit(colleague.send, url, "POST", {"status": "CANCELLED"}, (200, 409))
        assert sorted([a.result()[0], b.result()[0]]) == [200, 409]

    admin.send(f"/staff/admin/customers/{card_identity(guest)}", "PUT", {"active": False})
    guest.send("/customer/card", expected=403)
    barista.send("/staff/guests/phone", "POST", {"value": guest_phone}, expected=404)
    barista.send("/staff/orders/quote", "POST", favorite_basket, expected=403)
    menu_path = "/staff/admin/menu"
    details = {
        "name": "Напиток проверки " + key()[:8], "description": "", "type": "DRINK", "available": True,
    }
    long_name = admin.send(menu_path, "POST", {**details, "name": "☕️" * 51}, expected=400)
    assert "100 символов" in long_name["detail"]
    long_description = admin.send(menu_path, "POST", {**details, "description": "я" * 301}, expected=400)
    assert "300 символов" in long_description["detail"]
    test_item = admin.send(menu_path, "POST", details)
    item_id = test_item["id"]
    item_path = f"{menu_path}/{item_id}"
    assert test_item["variants"] == []
    assert test_item in admin.send(menu_path)
    assert all(item["id"] != item_id for item in barista.send("/staff/menu"))

    small_path = item_path + "/variants/SMALL"
    small = {"price": 900, "available": True}
    barista.send(small_path, "PUT", small, expected=403)
    admin.send(item_path + "/variants/ADDON", "PUT", small, expected=400)
    priced_variant = admin.send(small_path, "PUT", small)
    assert admin.send(small_path, "PUT", small) == priced_variant
    first_menu = next(item for item in barista.send("/staff/menu") if item["id"] == item_id)
    assert first_menu["variants"] == [priced_variant]
    priced_order = checkout(barista, draft(barista), priced_variant)

    medium_variant = admin.send(item_path + "/variants/MEDIUM", "PUT", {"price": 1100, "available": True})
    updated = admin.send(small_path, "PUT", {"price": 1000, "available": True})
    assert updated["id"] != priced_variant["id"]
    hidden = admin.send(small_path, "PUT", {"price": 1000, "available": False})
    assert hidden["id"] == updated["id"]
    updated_menu = next(item for item in barista.send("/staff/menu") if item["id"] == item_id)
    assert updated_menu["variants"] == [medium_variant]

    renamed = admin.send(item_path, "PUT", {**details, "name": details["name"] + " новый"})
    assert renamed["id"] != item_id
    assert [(v["size"], v["price"], v["available"]) for v in renamed["variants"]] == [
        ("SMALL", 1000, False), ("MEDIUM", 1100, True),
    ]
    assert all(item["id"] != item_id for item in barista.send("/staff/menu"))
    assert all(item["id"] != item_id for item in admin.send(menu_path))
    admin.send(small_path, "PUT", small, expected=404)
    saved_item, = barista.send(f"/staff/orders/{priced_order['id']}")["items"]
    assert (saved_item["variantId"], saved_item["unitPrice"], saved_item["name"], saved_item["size"]) == (
        priced_variant["id"], 900, test_item["name"], "SMALL"
    )
    renamed_path = f"{menu_path}/{renamed['id']}"
    expensive = admin.send(renamed_path + "/variants/LARGE", "PUT", {"price": "10000001", "available": True})
    assert expensive["price"] == 10_000_001
    adjustment = admin.send(renamed_path + "/variants/SMALL", "PUT", {"price": -500, "available": True})
    order_lines = [{"variantId": variant["id"], "unitPrice": variant["price"], "quantity": 1}
                   for variant in (expensive, adjustment)]
    assert barista.send("/staff/orders/quote", "POST", {"lines": order_lines, "points": 0})["total"] == 9_999_501
    barista.send("/staff/orders/quote", "POST", {"lines": order_lines[1:], "points": 0}, expected=400)
    admin.send("/staff/admin/menu/revisions", expected=(404, 405))

    print("OK: общий аккаунт, сессии касс, поиск по телефону, заказ и сверка по UUID, скидка, баллы, награды, конкуренция и цены позиций")


def card_identity(session):
    return session.send("/auth/me")["id"]


if __name__ == "__main__":
    run()
