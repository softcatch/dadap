#!/usr/bin/env python3
"""customer1에게 스토어·상품·구매 전/후가 다른 예시 문의 6건을 남긴다. 구매 후 문의는 시드 주문으로 남긴다. 같은 내용이 이미 있으면 건너뛴다.

실행: python3 demo/seed.py [주소]   (기본 http://localhost:3000, 문의 1건당 실제 LLM 1회)
"""
import http.cookiejar, json, sys, urllib.parse, urllib.request

BASE = sys.argv[1] if len(sys.argv) > 1 else "http://localhost:3000"
# (스토어, 모델, 내용, 구매 후면 True → 그 모델의 내 주문으로 문의)
SAMPLES = {   # customer2는 비워 둔다: 시연에서 "남의 문의는 안 보인다"가 빈 화면으로 드러난다
    "customer1": [
        ("루메나", "FAN STAND 3Z", "아이가 넘어뜨려서 날개 하나가 깨졌어요. 날개만 따로 살 수 있나요, 아니면 수리를 보내야 하나요?", True),
        ("쿠쿠전자", "CRP-JHP0610FG", "쓴 지 8개월 됐는데 내솥 코팅이 조금씩 벗겨져요. 무상으로 바꿀 수 있나요?", True),
        ("삼성전자", "갤럭시 S25", "박스만 뜯고 전원은 안 켰어요. 단순 변심으로 반품되나요?", True),
        ("한국엡손", "L3210", "잉크를 처음 넣었는데 인쇄가 흐리게 나와요. 초기 불량이면 교환되나요?", True),
        ("소니코리아", "WH-1000XM4", "사기 전에 여쭤봐요. 고장 나면 국내에서 A/S 받을 수 있는 제품인가요?", False),
        ("루메나", "FAN CLASSIC 3", "사기 전에 궁금해요. 충전 케이블이 들어 있나요?", False),
    ],
}


def session(user):
    s = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))
    s.open(BASE + "/api/login", urllib.parse.urlencode({"username": user, "password": "pass1234"}).encode())
    return s


def call(s, path, body=None):
    req = urllib.request.Request(BASE + path, json.dumps(body).encode() if body else None, {"Content-Type": "application/json"})
    return json.load(s.open(req, timeout=60))


for user, rows in SAMPLES.items():
    s = session(user)
    products = {(p["storeName"], p["model"]): p["id"] for p in call(s, "/api/products")}
    orders = {(o["storeName"], o["model"]): o["id"] for o in call(s, "/api/orders/mine")}
    mine = {q["content"] for q in call(s, "/api/inquiries/mine")}
    for store, model, text, bought in rows:
        if text in mine:
            print(f"{user} 건너뜀  {model}")
            continue
        target = {"orderId": orders[(store, model)]} if bought else {"productId": products[(store, model)]}
        q = call(s, "/api/inquiries", {**target, "content": text})
        print(f"{user} #{q['id']}  {'구매 후' if bought else '구매 전'}  {store} {model}  {q['status']}")
