"""
Spotifly backend — minimal FastAPI service.

Endpoints:
  GET /api/tracks/search?q=...&limit=...
  GET /api/recommendations?userId=...&seedIds=...&limit=...
  GET /api/user/{userId}/history
  GET /api/user/{userId}/liked
  GET /api/playlists/{playlistId}/import?userId=...
  GET /api/playlists/{playlistId}/recommendations?userId=...
  GET /health

Data is seeded locally. For production, replace seeds with real catalog
source (Spotify / iTunes / Last.fm / etc.) and add authentication.
"""

from typing import List, Optional

from fastapi import FastAPI, HTTPException, Query
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel

app = FastAPI(title="Spotifly API", version="1.0.0")

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=False,
    allow_methods=["*"],
    allow_headers=["*"],
)

# ---------------------------------------------------------------- seeds

# In-memory "catalog". Replace with DB / external API.
CATALOG: List[dict] = [
    {
        "id": "t1",
        "title": "Neon Nights",
        "artist": "Aurora Lane",
        "artistId": "a1",
        "album": "Midnight Circuit",
        "artwork": "https://picsum.photos/300/300?random=1",
        "duration": 204,
        "genres": ["electronic", "synthwave"],
        "mood": ["chill", "night"],
        "popularity": 0.86,
        "ageDays": 120,
    },
    {
        "id": "t2",
        "title": "Golden Hour",
        "artist": "Skyline",
        "artistId": "a2",
        "album": "Sunset Sessions",
        "artwork": "https://picsum.photos/300/300?random=2",
        "duration": 178,
        "genres": ["pop", "indie"],
        "mood": ["happy", "day"],
        "popularity": 0.72,
        "ageDays": 80,
    },
    {
        "id": "t3",
        "title": "Runaway",
        "artist": "Nova",
        "artistId": "a3",
        "album": "Velocity",
        "artwork": "https://picsum.photos/300/300?random=3",
        "duration": 221,
        "genres": ["edm", "electronic"],
        "mood": ["energy", "party"],
        "popularity": 0.91,
        "ageDays": 45,
    },
    {
        "id": "t4",
        "title": "Soft Echoes",
        "artist": "Luma",
        "artistId": "a4",
        "album": "Quiet Rooms",
        "artwork": "https://picsum.photos/300/300?random=4",
        "duration": 245,
        "genres": ["lofi", "ambient"],
        "mood": ["calm", "focus"],
        "popularity": 0.61,
        "ageDays": 200,
    },
    {
        "id": "t5",
        "title": "Heartbeat",
        "artist": "Mira",
        "artistId": "a5",
        "album": "Pulse",
        "artwork": "https://picsum.photos/300/300?random=5",
        "duration": 192,
        "genres": ["pop", "rnb"],
        "mood": ["romantic", "dance"],
        "popularity": 0.78,
        "ageDays": 60,
    },
    {
        "id": "t6",
        "title": "Midnight Drive",
        "artist": "Vector",
        "artistId": "a6",
        "album": "Night Shift",
        "artwork": "https://picsum.photos/300/300?random=6",
        "duration": 210,
        "genres": ["electronic", "synthwave"],
        "mood": ["night", "energy"],
        "popularity": 0.74,
        "ageDays": 30,
    },
    {
        "id": "t7",
        "title": "Golden Fields",
        "artist": "Skyline",
        "artistId": "a2",
        "album": "Open Country",
        "artwork": "https://picsum.photos/300/300?random=7",
        "duration": 185,
        "genres": ["folk", "indie"],
        "mood": ["happy", "day"],
        "popularity": 0.55,
        "ageDays": 90,
    },
    {
        "id": "t8",
        "title": "Deep Focus",
        "artist": "Luma",
        "artistId": "a4",
        "album": "Study Mode",
        "artwork": "https://picsum.photos/300/300?random=8",
        "duration": 300,
        "genres": ["ambient", "lofi"],
        "mood": ["calm", "focus"],
        "popularity": 0.58,
        "ageDays": 150,
    },
]

PLAYLISTS: dict[str, dict] = {
    "p1": {
        "id": "p1",
        "title": "Late Night Drive",
        "description": "Synthwave and night drives",
        "track_ids": ["t1", "t6", "t3"],
    },
    "p2": {
        "id": "p2",
        "title": "Study Beats",
        "description": "Lo-fi and ambient focus",
        "track_ids": ["t4", "t8"],
    },
}


def _track_obj(t: dict) -> dict:
    return {
        "id": t["id"],
        "title": t["title"],
        "artist": t["artist"],
        "album": t["album"],
        "artwork": t["artwork"],
        "duration": t["duration"],
        "genres": t["genres"],
        "mood": t["mood"],
        "popularity": t["popularity"],
        "ageDays": t["ageDays"],
    }


def _by_id(track_id: str) -> Optional[dict]:
    return next((t for t in CATALOG if t["id"] == track_id), None)


# ---------------------------------------------------------------- recommendation weights

WEIGHTS = {
    "artist_affinity": 0.28,
    "genre_affinity": 0.22,
    "collaborative_similarity": 0.18,
    "mood_affinity": 0.16,
    "popularity": 0.10,
    "freshness": 0.06,
}


def _build_profile(events: List[dict]) -> dict:
    """Build user taste profile from listening/liking events."""
    if not events:
        return {"artists": set(), "genres": set(), "moods": set(), "pop": 0.5, "freshness": 1.0}

    artists, genres, moods = set(), set(), set()
    pop_sum, fresh_sum = 0.0, 0.0
    for e in events:
        t = _by_id(e.get("trackId", ""))
        if not t:
            continue
        artists.add(t["artist"])
        genres.update(t["genres"])
        moods.update(t["mood"])
        pop_sum += t["popularity"]
        fresh_sum += 1.0 / (1.0 + t["ageDays"] / 30.0)
    n = max(len(events), 1)
    return {
        "artists": artists,
        "genres": genres,
        "moods": moods,
        "pop": pop_sum / n,
        "freshness": fresh_sum / n,
    }


def _score(track: dict, profile: dict) -> tuple[float, str]:
    reasons = []
    artist_hit = 1.0 if track["artist"] in profile["artists"] else 0.0
    genre_hit = 1.0 if any(g in profile["genres"] for g in track["genres"]) else 0.0
    mood_hit = 1.0 if any(m in profile["moods"] for m in track["mood"]) else 0.0
    pop_norm = min(track["popularity"] / 1.0, 1.0)
    fresh_norm = 1.0 / (1.0 + track["ageDays"] / 30.0)

    score = (
        WEIGHTS["artist_affinity"] * artist_hit
        + WEIGHTS["genre_affinity"] * genre_hit
        + WEIGHTS["collaborative_similarity"] * 0.5
        + WEIGHTS["mood_affinity"] * mood_hit
        + WEIGHTS["popularity"] * pop_norm
        + WEIGHTS["freshness"] * fresh_norm
    )

    if artist_hit > 0:
        reasons.append("Artist match")
    if genre_hit > 0:
        reasons.append("Genre match")
    if mood_hit > 0:
        reasons.append("Mood match")
    if pop_norm > 0.6:
        reasons.append("Popular")
    if fresh_norm > 0.6:
        reasons.append("Fresh")
    return score, " · ".join(reasons) if reasons else "Recommended"


def _history_events(user_id: str) -> List[dict]:
    """Return listening events for a user. Replace with DB lookup."""
    # Demo history: seed from a fixed set so recommendations work out-of-the-box.
    if user_id in ("demo-user", "default"):
        return [
            {"trackId": "t1"},
            {"trackId": "t3"},
            {"trackId": "t4"},
        ]
    # Example: replace with DB query
    return []


def _liked_tracks(user_id: str) -> List[dict]:
    if user_id in ("demo-user", "default"):
        return [_by_id("t1"), _by_id("t4"), _by_id("t6")]
    return []


def _recommend_for(user_id: str, seed_ids: List[str], limit: int) -> List[dict]:
    seeds = [_by_id(s) for s in seed_ids if _by_id(s)]
    if not seeds:
        seeds = _liked_tracks(user_id)
    if not seeds:
        # cold start: return popular + fresh
        pool = sorted(CATALOG, key=lambda t: (t["popularity"] - 0.01 * t["ageDays"] / 100.0), reverse=True)
        return [_scored(t) for t in pool[:limit]]

    # Combine seed and history events
    events = _history_events(user_id) + [{"trackId": s["id"]} for s in seeds]
    profile = _build_profile(events)

    # Candidate pool: catalog excluding seeds
    pool = [t for t in CATALOG if t["id"] not in {s["id"] for s in seeds}]
    scored = [(_score(t, profile)[0], t, _score(t, profile)[1]) for t in pool]
    scored.sort(key=lambda x: x[0], reverse=True)
    return [_scored(t, score, reason) for score, t, reason in scored[:limit]]


def _scored(track: dict, score: Optional[float] = None, reason: Optional[str] = None) -> dict:
    if score is None or reason is None:
        profile = _build_profile([{"trackId": track["id"]}])
        score, reason = _score(track, profile)
    return {"track": _track_obj(track), "score": round(score, 4), "reason": reason}


# ---------------------------------------------------------------- routes

@app.get("/health")
def health():
    return {"status": "ok", "version": "1.0.0"}


@app.get("/api/tracks/search")
def search_tracks(q: str = "", limit: int = Query(20, ge=1, le=50)):
    q = q.lower().strip()
    results = [
        t for t in CATALOG
        if not q or q in t["title"].lower() or q in t["artist"].lower() or q in t["album"].lower()
    ]
    return [_track_obj(t) for t in results[:limit]]


@app.get("/api/recommendations")
def recommendations(
    userId: str = Query("demo-user"),
    seedIds: str = Query("", description="comma-separated track IDs"),
    limit: int = Query(10, ge=1, le=25),
):
    ids = [s.strip() for s in seedIds.split(",") if s.strip()]
    recs = _recommend_for(userId, ids, limit)
    return {"user": userId, "seeds": ids, "recommendations": recs}


@app.get("/api/user/{userId}/history")
def history(userId: str, limit: int = Query(50, ge=1, le=200)):
    # Demo: replace with DB lookup
    return [_track_obj(t) for t in (_by_id(e.get("trackId", "")) or {} for e in _history_events(userId)) if t]


@app.get("/api/user/{userId}/liked")
def liked(userId: str):
    return [_track_obj(t) for t in _liked_tracks(user_id) if t]


@app.get("/api/playlists/{playlistId}/import")
def import_playlist(userId: str, playlistId: str):
    pl = PLAYLISTS.get(playlistId)
    if not pl:
        raise HTTPException(status_code=404, detail="Playlist not found")
    tracks = [_by_id(tid) for tid in pl["track_ids"] if _by_id(tid)]
    return {
        "id": pl["id"],
        "title": pl["title"],
        "description": pl["description"],
        "tracks": [_track_obj(t) for t in tracks],
    }


@app.get("/api/playlists/{playlistId}/recommendations")
def playlist_recommendations(userId: str, playlistId: str):
    pl = PLAYLISTS.get(playlistId)
    if not pl:
        raise HTTPException(status_code=404, detail="Playlist not found")
    ids = pl["track_ids"]
    recs = _recommend_for(userId, ids, 10)
    return recs
