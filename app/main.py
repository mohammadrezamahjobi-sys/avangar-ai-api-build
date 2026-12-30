import os
import secrets
from pathlib import Path
from uuid import uuid4

from fastapi import FastAPI, File, Header, HTTPException, UploadFile
from fastapi.middleware.cors import CORSMiddleware

APP_VERSION = "0.2.0"
DATA_DIR = Path(os.getenv("AVANGAR_DATA_DIR", "/var/data"))
AUDIO_DIR = DATA_DIR / "audio"
AUDIO_DIR.mkdir(parents=True, exist_ok=True)
MAX_AUDIO_BYTES = 25 * 1024 * 1024
ALLOWED_TYPES = {"audio/wav", "audio/x-wav", "audio/mpeg", "audio/mp4", "audio/aac", "audio/ogg", "audio/webm"}

app = FastAPI(title="Avangar AI API", version=APP_VERSION)
app.add_middleware(CORSMiddleware, allow_origins=["*"], allow_credentials=False,
                   allow_methods=["GET", "POST"], allow_headers=["*"])

def require_api_key(key):
    expected = os.getenv("AVANGAR_API_KEY", "").strip()
    if not expected:
        raise HTTPException(status_code=503, detail="API key is not configured.")
    if not key or not secrets.compare_digest(key, expected):
        raise HTTPException(status_code=401, detail="Invalid or missing API key.")

@app.get("/")
def root():
    return {"service": "Avangar AI API", "version": APP_VERSION, "status": "online", "health": "/health"}

@app.get("/health")
def health():
    return {"ok": True, "service": "avangar-api", "version": APP_VERSION}

@app.post("/v1/audio/samples")
async def upload_audio_sample(file: UploadFile = File(...), consent: bool = False,
                              x_api_key: str | None = Header(default=None)):
    require_api_key(x_api_key)
    if not consent:
        raise HTTPException(status_code=400, detail="Explicit voice-owner consent is required.")
    if file.content_type not in ALLOWED_TYPES:
        raise HTTPException(status_code=415, detail="Unsupported audio type.")
    suffix = Path(file.filename or "").suffix.lower()
    if suffix not in {".wav", ".mp3", ".m4a", ".aac", ".ogg", ".webm"}:
        suffix = ".audio"
    sample_id = str(uuid4())
    destination = AUDIO_DIR / f"{sample_id}{suffix}"
    size = 0
    try:
        with destination.open("wb") as out:
            while True:
                chunk = await file.read(1024 * 1024)
                if not chunk:
                    break
                size += len(chunk)
                if size > MAX_AUDIO_BYTES:
                    raise HTTPException(status_code=413, detail="Audio sample exceeds 25 MB.")
                out.write(chunk)
    except Exception:
        destination.unlink(missing_ok=True)
        raise
    finally:
        await file.close()
    return {"sample_id": sample_id, "status": "stored", "bytes": size,
            "message": "Audio stored. Voice training/conversion is not implemented yet."}
