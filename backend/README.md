# Spotifly Backend

FastAPI service providing:
- `/api/tracks/search` — catalog search
- `/api/recommendations` — recommendation engine with weights
- `/api/user/{userId}/history`, `/api/user/{userId}/liked` — user data
- `/api/playlists/{playlistId}/import` — playlist import
- `/api/playlists/{playlistId}/recommendations` — playlist-based recommendations

## Run locally
```bash
python -m venv venv
source venv/bin/activate
pip install -r requirements.txt
uvicorn app:app --reload --port 8080
```
Health: http://localhost:8080/health

## Docker
```bash
docker build -t spotifly-backend .
docker run -p 8080:8080 spotifly-backend
```

## Notes
- Data is in-memory seeds; replace with a real DB / external catalog.
- Add auth (JWT/API keys) before public deployment.
- Keep secrets out of git; use `.env` (see `.env.example`).
