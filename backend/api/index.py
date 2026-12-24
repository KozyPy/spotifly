"""
Vercel entry point for the Spotifly FastAPI app.

Vercel runs this as a serverless function; FastAPI is served via ASGI adapter.
Make sure your vercel.json routes all requests here.
"""

from app import app  # noqa: F401  (re-exported for Vercel)
