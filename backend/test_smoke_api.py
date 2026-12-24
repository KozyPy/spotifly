"""
Optional HTTP smoke test using FastAPI's TestClient (requires fastapi+httpx).
If FastAPI isn't installed, this file is skipped.

Run:  python3 test_smoke_api.py
"""

try:
    from fastapi.testclient import TestClient
except ImportError:
    print("SKIP: fastapi/httpx not installed; install with: pip install fastapi httpx")
    raise SystemExit(0)

import app as backend


def main() -> None:
    client = TestClient(backend.app)

    r = client.get("/health")
    assert r.status_code == 200 and r.json()["status"] == "ok"
    print("PASS: /health")

    r = client.get("/api/tracks/search", params={"q": "night", "limit": 5})
    assert r.status_code == 200
    assert len(r.json()) >= 1
    print("PASS: /api/tracks/search returns", len(r.json()), "tracks")

    r = client.get("/api/recommendations", params={"userId": "demo-user", "seedIds": "t1,t3", "limit": 3})
    assert r.status_code == 200
    payload = r.json()
    assert "recommendations" in payload
    assert len(payload["recommendations"]) >= 1
    print("PASS: /api/recommendations returns", len(payload["recommendations"]), "candidates")

    r = client.get("/api/playlists/p1/import", params={"userId": "demo-user"})
    assert r.status_code == 200
    data = r.json()
    assert data["id"] == "p1" and len(data["tracks"]) >= 1
    print("PASS: /api/playlists/p1/import returns", len(data["tracks"]), "tracks")

    r = client.get("/api/user/demo-user/history")
    assert r.status_code == 200
    print("PASS: /api/user/demo-user/history returns", len(r.json()), "tracks")

    r = client.get("/api/playlists/p1/recommendations", params={"userId": "demo-user"})
    assert r.status_code == 200
    print("PASS: /api/playlists/p1/recommendations returns", len(r.json()), "candidates")

    print("\nAll HTTP smoke tests passed ✅")


if __name__ == "__main__":
    main()
