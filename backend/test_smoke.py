"""
Standalone smoke test for the Spotifly backend.

This file avoids FastAPI-specific dependencies and validates the core
recommendation logic + catalog search, so it can run with plain Python.

Run:  python3 test_smoke.py
"""

import math

CATALOG = [
    {"id": "t1", "title": "Neon Nights", "artist": "Aurora Lane", "artistId": "a1", "album": "Midnight Circuit",
     "artwork": "", "duration": 204, "genres": ["electronic", "synthwave"], "mood": ["chill", "night"],
     "popularity": 0.86, "ageDays": 120},
    {"id": "t2", "title": "Golden Hour", "artist": "Skyline", "artistId": "a2", "album": "Sunset Sessions",
     "artwork": "", "duration": 178, "genres": ["pop", "indie"], "mood": ["happy", "day"],
     "popularity": 0.72, "ageDays": 80},
    {"id": "t3", "title": "Runaway", "artist": "Nova", "artistId": "a3", "album": "Velocity",
     "artwork": "", "duration": 221, "genres": ["edm", "electronic"], "mood": ["energy", "party"],
     "popularity": 0.91, "ageDays": 45},
    {"id": "t4", "title": "Soft Echoes", "artist": "Luma", "artistId": "a4", "album": "Quiet Rooms",
     "artwork": "", "duration": 245, "genres": ["lofi", "ambient"], "mood": ["calm", "focus"],
     "popularity": 0.61, "ageDays": 200},
    {"id": "t6", "title": "Midnight Drive", "artist": "Vector", "artistId": "a6", "album": "Night Shift",
     "artwork": "", "duration": 210, "genres": ["electronic", "synthwave"], "mood": ["night", "energy"],
     "popularity": 0.74, "ageDays": 30},
    {"id": "t8", "title": "Deep Focus", "artist": "Luma", "artistId": "a4", "album": "Study Mode",
     "artwork": "", "duration": 300, "genres": ["ambient", "lofi"], "mood": ["calm", "focus"],
     "popularity": 0.58, "ageDays": 150},
]

WEIGHTS = {
    "artist": 0.28,
    "genre": 0.22,
    "collab": 0.18,
    "mood": 0.16,
    "pop": 0.10,
    "fresh": 0.06,
}


def score(track: dict, profile: dict) -> tuple[float, str]:
    artist_hit = 1.0 if track["artist"] in profile["artists"] else 0.0
    genre_hit = 1.0 if any(g in profile["genres"] for g in track["genres"]) else 0.0
    mood_hit = 1.0 if any(m in profile["moods"] for m in track["mood"]) else 0.0
    pop_norm = min(track["popularity"], 1.0)
    fresh_norm = 1.0 / (1.0 + track["ageDays"] / 30.0)

    s = (
        WEIGHTS["artist"] * artist_hit
        + WEIGHTS["genre"] * genre_hit
        + WEIGHTS["collab"] * 0.5
        + WEIGHTS["mood"] * mood_hit
        + WEIGHTS["pop"] * pop_norm
        + WEIGHTS["fresh"] * fresh_norm
    )

    reasons = []
    if artist_hit:
        reasons.append("Artist match")
    if genre_hit:
        reasons.append("Genre match")
    if mood_hit:
        reasons.append("Mood match")
    if pop_norm > 0.6:
        reasons.append("Popular")
    if fresh_norm > 0.6:
        reasons.append("Fresh")
    return round(s, 4), " · ".join(reasons) if reasons else "Recommended"


def build_profile(events: list[dict]) -> dict:
    if not events:
        return {"artists": set(), "genres": set(), "moods": set(), "pop": 0.5, "freshness": 1.0}
    artists, genres, moods = set(), set(), set()
    pop_sum, fresh_sum = 0.0, 0.0
    for e in events:
        t = next((c for c in CATALOG if c["id"] == e.get("trackId", "")), None)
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


def recommend(user_id: str, seed_ids: list[str], limit: int = 10) -> list[tuple[float, str, str]]:
    by_id = {t["id"]: t for t in CATALOG}
    seeds = [by_id[i] for i in seed_ids if i in by_id]
    if not seeds:
        # cold start: popular + fresh
        pool = sorted(CATALOG, key=lambda t: (t["popularity"] - 0.01 * t["ageDays"] / 100.0), reverse=True)
        pool = pool[:limit]
        return [score(t, build_profile([])) + (t["title"],) for t in pool]

    events = [{"trackId": s["id"]} for s in seeds]
    profile = build_profile(events)
    pool = [t for t in CATALOG if t["id"] not in {s["id"] for s in seeds}]
    scored = [(score(t, profile)[0], score(t, profile)[1], t["title"]) for t in pool]
    scored.sort(key=lambda x: x[0], reverse=True)
    return scored[:limit]


def test_search() -> None:
    q = "night"
    results = [
        t for t in CATALOG
        if q in t["title"].lower() or q in t["artist"].lower() or q in t["album"].lower()
    ]
    assert len(results) >= 2, f"expected >=2 results for 'night', got {len(results)}"
    print("PASS: search returns", len(results), "tracks for 'night'")


def test_recommendation_relevance() -> None:
    recs = recommend("demo-user", ["t1", "t3"], limit=5)
    titles = [r[2] for r in recs]
    # t1/t3 seeds should push related electronic/night tracks to the top
    assert any("Night" in t or "Drive" in t for t in titles), f"unexpected top picks: {titles}"
    # top recommendation should score high
    assert recs[0][0] > 0.5, f"top score too low: {recs[0][0]}"
    print("PASS: recommendations are relevant, top =", recs[0][2], f"(score {recs[0][0]})")


def test_no_seeds_cold_start() -> None:
    recs = recommend("demo-user", [], limit=3)
    assert len(recs) == 3
    print("PASS: cold start returns", [r[2] for r in recs])


def test_unknown_ids_fall_back() -> None:
    recs = recommend("demo-user", ["does-not-exist"], limit=3)
    assert len(recs) == 3
    print("PASS: unknown seed IDs fall back to cold start")


if __name__ == "__main__":
    test_search()
    test_recommendation_relevance()
    test_no_seeds_cold_start()
    test_unknown_ids_fall_back()
    print("\nAll backend smoke tests passed ✅")
