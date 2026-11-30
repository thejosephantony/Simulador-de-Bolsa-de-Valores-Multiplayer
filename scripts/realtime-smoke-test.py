import base64
import json
import time
import uuid
import urllib.request
from datetime import datetime, timezone

import websocket


AUTH = "http://localhost:8081"
MARKET = "http://localhost:8082"
REALTIME = "http://localhost:8085"
BROKER = "http://localhost:15672/api"
PROMETHEUS = "http://localhost:9090"

ORIGIN = "http://localhost:5173"

BROKER_AUTH = "Basic " + base64.b64encode(
    b"stock_market:stock_market"
).decode()


def request(url, method="GET", data=None, token=None, headers=None):
    headers = dict(headers or {})

    if token:
        headers["Authorization"] = "Bearer " + token

    body = None

    if data is not None:
        body = json.dumps(data).encode()
        headers["Content-Type"] = "application/json"

    req = urllib.request.Request(
        url, data=body, headers=headers, method=method
    )

    with urllib.request.urlopen(req, timeout=10) as response:
        raw = response.read()

        if not raw:
            return None

        return json.loads(raw)


def eventually(check, timeout=60):
    deadline = time.monotonic() + timeout
    last_error = None

    while time.monotonic() < deadline:
        try:
            result = check()

            if result:
                return result

        except Exception as exc:
            last_error = exc

        time.sleep(1)

    raise AssertionError(
        f"Condicao nao satisfeita: {last_error}"
    )


def register():
    name = "rt_" + uuid.uuid4().hex[:12]

    return request(
        AUTH + "/api/v1/auth/register",
        method="POST",
        data={
            "username": name,
            "email": name + "@example.com",
            "password": "RealtimeTest123!",
        },
    )["accessToken"]


def send(ws, command, headers=None):
    lines = [command]

    for key, value in (headers or {}).items():
        lines.append(f"{key}:{value}")

    ws.send("\n".join(lines) + "\n\n\0")


def receive(ws):
    try:
        raw = ws.recv()

        if isinstance(raw, bytes):
            raw = raw.decode()

        return raw

    except websocket.WebSocketTimeoutException:
        return None


def connect(token):
    ws = websocket.create_connection(
        "ws://localhost:8085/ws/websocket",
        origin=ORIGIN,
        timeout=5,
    )

    send(
        ws,
        "CONNECT",
        {
            "accept-version": "1.2",
            "host": "localhost",
            "heart-beat": "0,0",
            "Authorization": "Bearer " + token,
        },
    )

    frame = receive(ws)

    assert frame and "CONNECTED\n" in frame, frame

    ws.settimeout(0.5)

    return ws


def subscribe(ws, subscription, destination):
    send(
        ws,
        "SUBSCRIBE",
        {
            "id": subscription,
            "destination": destination,
            "ack": "auto",
        },
    )


def expect_message(ws, predicate, timeout=30):
    deadline = time.monotonic() + timeout

    while time.monotonic() < deadline:
        frame = receive(ws)

        if frame and predicate(frame):
            return frame

    raise AssertionError("Notificacao esperada nao recebida")


def expect_no_private_message(ws, seconds=4):
    deadline = time.monotonic() + seconds

    while time.monotonic() < deadline:
        frame = receive(ws)

        if frame and "MESSAGE\n" in frame:
            assert "subscription:private" not in frame, (
                "Evento privado recebido por outro investidor"
            )


def expect_rejected(ws):
    deadline = time.monotonic() + 10

    while time.monotonic() < deadline:
        try:
            frame = receive(ws)

            if frame and "ERROR\n" in frame:
                return

            if frame == "":
                return

        except websocket.WebSocketConnectionClosedException:
            return

    raise AssertionError("Operacao indevida nao foi rejeitada")


def publish(payload, event_id, routing_key):
    result = request(
        BROKER + "/exchanges/%2F/market.events/publish",
        method="POST",
        headers={"Authorization": BROKER_AUTH},
        data={
            "properties": {
                "message_id": event_id,
                "content_type": "application/json",
                "delivery_mode": 2,
            },
            "routing_key": routing_key,
            "payload": payload,
            "payload_encoding": "string",
        },
    )

    assert result["routed"]


def event(asset_id):
    event_id = str(uuid.uuid4())

    payload = {
        "eventId": event_id,
        "type": "book.changed",
        "version": 1,
        "assetId": asset_id,
        "sequence": 1,
        "timestamp": datetime.now(timezone.utc).isoformat(),
        "correlationId": None,
        "userId": None,
        "data": {},
    }

    return event_id, json.dumps(payload)


def dlq_size():
    result = request(
        BROKER + "/queues/%2F/market.realtime.events.dlq",
        headers={"Authorization": BROKER_AUTH},
    )

    return result["messages"]


def presence(token):
    return request(
        REALTIME + "/api/v1/presence",
        token=token,
    )["onlineInvestors"]


def metric(result):
    with urllib.request.urlopen(
        REALTIME + "/actuator/prometheus", timeout=10
    ) as response:
        lines = response.read().decode().splitlines()

    for line in lines:
        if (
            line.startswith("realtime_events_total{")
            and f'result="{result}"' in line
        ):
            return float(line.split()[-1])

    raise AssertionError("Metrica ausente: " + result)


def prometheus_up():
    result = request(
        PROMETHEUS
        + "/api/v1/query?query=up%7Binstance%3D%22realtime-service%3A8085%22%7D"
    )

    samples = result["data"]["result"]

    return any(float(item["value"][1]) == 1 for item in samples)


def main():
    eventually(
        lambda: request(REALTIME + "/actuator/health")["status"]
        == "UP"
    )

    token_a = register()
    token_b = register()

    asset_id = request(MARKET + "/api/v1/assets")[0]["id"]

    clients = []

    try:
        ws_a = connect(token_a)
        clients.append(ws_a)

        ws_b = connect(token_b)
        clients.append(ws_b)

        eventually(lambda: presence(token_a) == 2)

        print("OK: dois investidores conectados")

        ws_a2 = connect(token_a)
        clients.append(ws_a2)

        time.sleep(1)

        assert presence(token_a) == 2

        ws_a2.close()

        print("OK: multiplas abas contam apenas uma vez")

        subscribe(ws_a, "private", "/user/queue/orders")
        subscribe(ws_b, "private", "/user/queue/orders")

        subscribe(ws_a, "public", "/topic/market")
        subscribe(ws_b, "public", "/topic/market")

        time.sleep(2)

        event_id, payload = event(asset_id)

        publish(
            payload,
            event_id,
            "market.public.book.changed",
        )

        expect_message(
            ws_a, lambda frame: event_id in frame
        )

        expect_message(
            ws_b, lambda frame: event_id in frame
        )

        print("OK: notificacao publica para os dois clientes")

        previous_duplicates = metric("duplicate")

        publish(
            payload,
            event_id,
            "market.public.book.changed",
        )

        eventually(
            lambda: metric("duplicate") > previous_duplicates
        )

        print("OK: mensagem duplicada identificada")

        order = request(
            MARKET + "/api/v1/orders",
            method="POST",
            token=token_a,
            data={
                "assetId": asset_id,
                "side": "BUY",
                "price": 1,
                "quantity": 1,
            },
        )

        try:
            expect_message(
                ws_a,
                lambda frame: (
                    "subscription:private" in frame
                    and "order.changed" in frame
                ),
            )

            expect_no_private_message(ws_b)

            print("OK: evento privado isolado por investidor")

        finally:
            request(
                MARKET + "/api/v1/orders/" + order["id"],
                method="DELETE",
                token=token_a,
            )

        forbidden = connect(token_a)
        clients.append(forbidden)

        subscribe(
            forbidden,
            "forbidden",
            "/queue/orders",
        )

        expect_rejected(forbidden)

        print("OK: inscricao direta em fila bloqueada")

        unauthorized = websocket.create_connection(
            "ws://localhost:8085/ws/websocket",
            origin=ORIGIN,
            timeout=1,
        )

        clients.append(unauthorized)

        send(
            unauthorized,
            "CONNECT",
            {
                "accept-version": "1.2",
                "host": "localhost",
            },
        )

        expect_rejected(unauthorized)

        print("OK: conexao sem token bloqueada")

        before = dlq_size()

        publish(
            "{invalid",
            str(uuid.uuid4()),
            "market.public.book.changed",
        )

        eventually(lambda: dlq_size() > before)

        print("OK: mensagem invalida encaminhada para DLQ")

        assert metric("processed") > 0
        assert metric("invalid") > 0

        eventually(prometheus_up)

        print("OK: metricas coletadas pelo Prometheus")

    finally:
        for client in clients:
            client.close()

    eventually(lambda: presence(token_a) == 0)

    print("OK: presenca atualizada apos desconexao")
    print("REALTIME SMOKE TEST PASSED")


if __name__ == "__main__":
    main()