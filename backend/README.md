# Spotifly Backend

FastAPI service providing:
- `/api/tracks/search` — catalog search
- `/api/recommendations` — recommendation engine with weights
- `/api/user/{userId}/history`, `/api/user/{userId}/liked` — user data
- `/api/playlists/{playlistId}/import` — playlist import
- `/api/playlists/{playlistId}/recommendations` — playlist-based recommendations

## Run locally (standard)
```bash
python -m venv venv
source venv/bin/activate
pip install -r requirements.txt
uvicorn app:app --reload --port 8080
```
Health: http://localhost:8080/health

## Deploy to Vercel (serverless)
The `backend/` folder is a Vercel project.

1. Push this repo (or just `backend/`) to GitHub.
2. In Vercel: **Add New → Project → Import** your repo.
3. Set **Root Directory** to `backend`.
4. Framework Preset: **Other** (Vercel auto-detects `api/index.py` + `vercel.json`).
5. Build/Output: leave defaults (`vercel.json` handles the function).
6. Deploy.

After deploy you get a URL like:
`https://<project>.vercel.app`

Test:
- `https://<project>.vercel.app/health`
- `https://<project>.vercel.app/api/tracks/search?q=night&limit=5`
- `https://<project>.vercel.app/api/recommendations?userId=demo-user&seedIds=t1,t3&limit=5`

### Notes for Vercel
- Vercel functions are **serverless**: in-memory seeds reset on cold starts.
  For persistent data, replace `CATALOG`/`PLAYLISTS` with a database (Postgres, Redis, etc.)
  or call an external catalog API.
- `requirements.txt` intentionally excludes `uvicorn` (not needed for Vercel).
- Keep secrets in Vercel **Environment Variables** (never commit `.env`).
- If your Vercel project expects a specific output directory, adjust `vercel.json`
  or set Root Directory to the folder containing `api/`.
