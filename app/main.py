import os
import math
import wave
import struct
import secrets
from pathlib import Path
from uuid import uuid4

from fastapi import FastAPI, File, Header, HTTPException, UploadFile
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import FileResponse
from pydantic import BaseModel, Field

APP_VERSION = "0.3.0"
DATA_DIR = Path(os.getenv("AVANGAR_DATA_DIR", "/tmp/avangar-data"))
AUDIO_DIR = DATA_DIR / "audio"
OUTPUT_DIR = DATA_DIR / "outputs"
AUDIO_DIR.mkdir(parents=True, exist_ok=True)
OUTPUT_DIR.mkdir(parents=True, exist_ok=True)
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

class MusicRequest(BaseModel):
    title: str = Field(default="Avangar composition", max_length=80)
    style: str = Field(default="ambient", pattern="^(ambient|cinematic|electronic|lofi)$")
    bpm: int = Field(default=90, ge=50, le=160)
    duration_seconds: int = Field(default=12, ge=4, le=30)

def make_music(req: MusicRequest, destination: Path):
    """Create an original procedural musical sketch as a downloadable WAV."""
    sample_rate = 22050
    total = sample_rate * req.duration_seconds
    beat = 60.0 / req.bpm
    progressions = {
        "ambient": [220.00, 261.63, 329.63, 293.66],
        "cinematic": [146.83, 196.00, 220.00, 174.61],
        "electronic": [110.00, 164.81, 196.00, 146.83],
        "lofi": [130.81, 164.81, 196.00, 174.61],
    }
    roots = progressions[req.style]
    with wave.open(str(destination), "wb") as out:
        out.setnchannels(1)
        out.setsampwidth(2)
        out.setframerate(sample_rate)
        chunk = bytearray()
        for i in range(total):
            t = i / sample_rate
            bar = int(t / (beat * 4))
            root = roots[bar % len(roots)]
            phase = t % (beat * 4)
            fade_in = min(1.0, t / 0.35)
            fade_out = min(1.0, max(0.0, (req.duration_seconds - t) / 0.8))
            envelope = min(1.0, phase / 0.08) * math.exp(-phase / (beat * 5))
            pad = (math.sin(2 * math.pi * root * t) +
                   0.48 * math.sin(2 * math.pi * root * 1.25 * t) +
                   0.28 * math.sin(2 * math.pi * root * 1.5 * t)) * 0.12
            pulse = 0.0
            if req.style in ("electronic", "lofi") and phase < 0.12:
                pulse = math.sin(2 * math.pi * (55 + 35 * (1 - phase / 0.12)) * phase) * 0.16 * (1 - phase / 0.12)
            if req.style == "cinematic":
                pulse += math.sin(2 * math.pi * root * 2 * t) * 0.035 * envelope
            sample = max(-0.95, min(0.95, (pad + pulse) * fade_in * fade_out))
            chunk.extend(struct.pack("<h", int(sample * 32767)))
            if len(chunk) >= 65536:
                out.writeframesraw(chunk)
                chunk.clear()
        if chunk:
            out.writeframesraw(chunk)

@app.get("/")
def root():
    return {"service": "Avangar AI API", "version": APP_VERSION, "status": "online", "health": "/health"}

@app.get("/health")
def health():
    return {"ok": True, "service": "avangar-api", "version": APP_VERSION}

@app.get("/v1/capabilities")
def capabilities():
    return {
        "service": "avangar-api",
        "version": APP_VERSION,
        "available": {
            "health_check": True,
            "capability_discovery": True,
            "procedural_music_wav": True,
            "voice_sample_upload": True,
            "voice_cloning_or_singing": False,
            "ai_image_generation_or_editing": False,
            "video_editing_or_generation": False
        },
        "notes": {
            "music": "Creates an original procedural musical sketch, not an ML-generated vocal/song.",
            "voice": "Secure-consent sample intake only; voice model inference is not installed.",
            "image": "Image model is not installed.",
            "video": "Video processing engine is not installed."
        }
    }

@app.post("/v1/music/generate")
def generate_music(req: MusicRequest):
    output_id = str(uuid4())
    destination = OUTPUT_DIR / f"{output_id}.wav"
    try:
        make_music(req, destination)
    except Exception as exc:
        destination.unlink(missing_ok=True)
        raise HTTPException(status_code=500, detail=f"Music generation failed: {type(exc).__name__}")
    return {
        "id": output_id,
        "status": "completed",
        "title": req.title,
        "style": req.style,
        "bpm": req.bpm,
        "duration_seconds": req.duration_seconds,
        "format": "wav",
        "download_url": f"/v1/files/{output_id}"
    }

@app.get("/v1/files/{output_id}")
def download_output(output_id: str):
    if not output_id.replace("-", "").isalnum() or len(output_id) != 36:
        raise HTTPException(status_code=400, detail="Invalid output id.")
    target = OUTPUT_DIR / f"{output_id}.wav"
    if not target.is_file():
        raise HTTPException(status_code=404, detail="Output not found. Temporary files may be cleared after a service restart.")
    return FileResponse(target, media_type="audio/wav", filename=f"avangar-{output_id}.wav")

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
