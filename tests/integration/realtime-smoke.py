"""Teste de referência, somente no Compose descartável. Requer websocket-client."""
import json
import time
import urllib.request
import websocket

AUTH = "http://localhost:8081"
MARKET = "http://localhost:8082"
REALTIME = "http://localhost:8085"
WS = "ws://localhost:8085/ws-native"

def request(url, token=None, body=None):
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    data = None if body is None else json.dumps(body).encode()
    with urllib.request.urlopen(urllib.request.Request(url, data=data, headers=headers), timeout=10) as response:
        return json.load(response)

def login(user):
    return request(AUTH + "/api/v1/auth/login", body={"identifier": user, "password": "Demo@2026!"})["accessToken"]

def send(ws, command, headers):
    ws.send(command + "\n" + "\n".join(headers) + "\n\n\x00")

def open_socket(token=None):
    ws = websocket.create_connection(WS, timeout=5, origin="http://localhost:5173", subprotocols=["v12.stomp"])
    headers = ["accept-version:1.2", "host:localhost", "heart-beat:0,0"]
    if token:
        headers.append("Authorization:Bearer " + token)
    send(ws, "CONNECT", headers)
    return ws

def connect(token):
    ws = open_socket(token)
    assert ws.recv().lstrip().startswith("CONNECTED"), "CONNECT não confirmado"
    return ws

def denied(ws):
    try:
        frame = ws.recv()
        assert not frame or frame.lstrip().startswith("ERROR"), "Comando indevido aceito"
    except websocket.WebSocketConnectionClosedException:
        pass
    finally:
        ws.close()

def subscribe(ws, dest, sub):
    send(ws, "SUBSCRIBE", ["id:" + sub, "destination:" + dest, "ack:auto"])

def presence(token, count):
    deadline = time.monotonic() + 10
    while time.monotonic() < deadline:
        if request(REALTIME + "/api/v1/realtime/presence", token)["connectedInvestors"] == count:
            return
        time.sleep(.2)
    raise AssertionError("Presença não convergiu")

def collect(ws, seconds):
    frames = []
    deadline = time.monotonic() + seconds
    while time.monotonic() < deadline:
        ws.settimeout(max(.1, deadline - time.monotonic()))
        try:
            frames.extend(frame for frame in ws.recv().split("\x00") if frame.strip())
        except websocket.WebSocketTimeoutException:
            break
    return frames

a, b = login("demo_investidor1"), login("demo_investidor2")
denied(open_socket())
denied(open_socket("invalid"))
bad = connect(a)
subscribe(bad, "/queue/orders-other", "bad")
denied(bad)
bad = connect(a)
send(bad, "SEND", ["destination:/topic/market"])
denied(bad)

ws_a, ws_b, second_a = connect(a), connect(b), connect(a)
try:
    presence(a, 2)
    second_a.close()
    presence(a, 2)
    for ws in (ws_a, ws_b):
        subscribe(ws, "/topic/market", "public")
        subscribe(ws, "/user/queue/orders", "orders")
    time.sleep(1)
    asset = request(MARKET + "/api/v1/assets")[0]["id"]
    order = request(MARKET + "/api/v1/orders", a, {"assetId": asset, "side": "BUY", "price": 1, "quantity": 1})
    frames_a = collect(ws_a, 12)
    frames_b = collect(ws_b, 3)
    assert any("subscription:public" in x for x in frames_a), "A sem evento público"
    assert any("subscription:public" in x for x in frames_b), "B sem evento público"
    assert any("subscription:orders" in x and order["id"] in x for x in frames_a), "A sem evento privado"
    assert not any("subscription:orders" in x and order["id"] in x for x in frames_b), "Vazamento de ordem"
    ws_b.close()
    presence(a, 1)
    ws_b = connect(b)
    presence(a, 2)
finally:
    ws_a.close()
    ws_b.close()
    second_a.close()
print("Realtime smoke: autenticação, autorização, presença e isolamento aprovados")
