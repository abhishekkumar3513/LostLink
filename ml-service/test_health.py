import asyncio

from httpx import ASGITransport, AsyncClient

from main import app


def test_health_is_live_without_inference():
    asyncio.run(check_health())


async def check_health():
    transport = ASGITransport(app=app)
    async with AsyncClient(transport=transport, base_url="http://test") as client:
        first = await client.get("/health")
        assert first.status_code == 200
        assert first.json()["status"] == "UP"
        assert first.json()["models_loaded"] == 0
        second = await client.get("/health")
        assert second.json()["uptime_seconds"] > first.json()["uptime_seconds"]


def test_internal_contract(monkeypatch):
    monkeypatch.setenv("ML_SECRET", "test")
    asyncio.run(check_access())


async def check_access():
    async with AsyncClient(transport=ASGITransport(app=app), base_url="http://test") as client:
        data = {"text": "bag", "images": []}
        path = "/internal/embed"
        assert (await client.post(path, json=data)).status_code == 403
        headers = {"X-ML-Key": "test"}
        assert (await client.post(path, json=data, headers=headers)).status_code == 503
        data["privateDetails"] = "excluded"
        assert (await client.post(path, json=data, headers=headers)).status_code == 422
