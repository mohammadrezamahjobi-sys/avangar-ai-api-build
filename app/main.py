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

APP_VERSION = "0.4.0"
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
    duration_seconds: int = Field(default=24, ge=4, le=60)


def make_music(req: MusicRequest, destination: Path):
    """Render an original layered, instrumental procedural arrangement as stereo WAV."""
    sample_rate = 22050
    total = sample_rate * req.duration_seconds
    beat = 60.0 / req.bpm
    bar_len = beat * 4
    # Chord roots and triads in a minor-key palette.
    progressions = {
        "ambient": ([220.00, 174.61, 196.00, 146.83], [0, 3, 5, 2]),
        "cinematic": ([146.83, 196.00, 220.00, 174.61], [0, 3, 5, 2]),
        "electronic": ([110.00, 130.81, 164.81, 146.83], [0, 3, 5, 2]),
        "lofi": ([130.81, 110.00, 146.83, 123.47], [0, 3, 5, 2]),
    }
    roots, _ = progressions[req.style]
    # A pentatonic melody avoids harsh clashes with the chord bed.
    scale = [0, 3, 5, 7, 10, 12, 15, 17]
    melody_pattern = [4, 2, 1, 3, 5, 3, 2, 0, 2, 4, 6, 5, 3, 1, 2, 4]
    sample_bytes = bytearray()

    def note(freq, t, decay, bright=False):
        phase = 2.0 * math.pi * freq * t
        fundamental = math.sin(phase)
        if bright:
            return (fundamental + 0.32 * math.sin(2 * phase) +
                    0.12 * math.sin(3 * phase)) * math.exp(-t / decay)
        return (fundamental + 0.22 * math.sin(2 * phase)) * math.exp(-t / decay)

    with wave.open(str(destination), "wb") as out:
        out.setnchannels(2)
        out.setsampwidth(2)
        out.setframerate(sample_rate)
        for i in range(total):
            t = i / sample_rate
            bar = int(t / bar_len)
            beat_pos = (t % bar_len) / beat
            beat_index = int(beat_pos)
            beat_phase = (t % beat)
            root = roots[bar % len(roots)]
            fade_in = min(1.0, t / 0.5)
            fade_out = min(1.0, max(0.0, (req.duration_seconds - t) / 1.2))

            # Wide-feeling chord pad, built from three chord tones.
            pad_env = 0.72 + 0.28 * math.sin(2 * math.pi * 0.11 * t)
            pad = (
                math.sin(2 * math.pi * root * t) +
                0.62 * math.sin(2 * math.pi * root * 1.25 * t) +
                0.38 * math.sin(2 * math.pi * root * 1.5 * t)
            ) * 0.105 * pad_env

            # A repeating melodic phrase with a plucked, bell-like envelope.
            eighth = beat / 2
            step = int((t % bar_len) / eighth)
            step_phase = (t % eighth)
            melody_idx = melody_pattern[(bar * 2 + step) % len(melody_pattern)]
            melody_freq = root * (2 ** (scale[melody_idx] / 12.0))
            melody = note(melody_freq, step_phase, 0.34, True) * 0.105
            if req.style == "ambient":
                melody *= 0.62
            if step not in (0, 2, 4, 6):
                melody *= 0.68

            # Rounded bass anchors the harmony.
            bass = math.sin(2 * math.pi * (root / 2) * t) * 0.10
            if beat_index in (0, 2):
                bass *= 1.0
            else:
                bass *= 0.48

            drums = 0.0
            if req.style in ("electronic", "lofi"):
                # Soft kick on each beat; snare/clap on beats 2 and 4.
                if beat_phase < 0.18:
                    kick_f = 48.0 + 65.0 * math.exp(-beat_phase * 22.0)
                    drums += math.sin(2 * math.pi * kick_f * beat_phase) * 0.22 * math.exp(-beat_phase * 20.0)
                if beat_index in (1, 3) and beat_phase < 0.11:
                    noise = math.sin(2 * math.pi * 1733 * t) * math.sin(2 * math.pi * 997 * t)
                    drums += noise * 0.075 * math.exp(-beat_phase * 35.0)
                if beat_phase < 0.035:
                    hat = math.sin(2 * math.pi * 6200 * t) * math.sin(2 * math.pi * 3911 * t)
                    drums += hat * 0.025 * math.exp(-beat_phase * 90.0)

            if req.style == "cinematic":
                swell = max(0.0, math.sin(math.pi * (t % (bar_len * 2)) / (bar_len * 2)))
                drums += math.sin(2 * math.pi * (root * 0.5) * t) * swell * 0.045

            mix = (pad + melody + bass + drums) * fade_in * fade_out
            mix = max(-0.92, min(0.92, mix))
            # Gentle stereo spread by slightly offsetting the melodic component.
            side = (pad * 0.92 + melody * 0.78 + bass + drums * 0.82) * fade_in * fade_out
            side = max(-0.92, min(0.92, side))
            sample_bytes.extend(struct.pack("<hh", int(mix * 32767), int(side * 32767)))
            if len(sample_bytes) >= 65536:
                out.writeframesraw(sample_bytes)
                sample_bytes.clear()
        if sample_bytes:
            out.writeframesraw(sample_bytes)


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
            "layered_stereo_arrangement": True,
            "voice_sample_upload": True,
            "voice_cloning_or_singing": False,
            "ai_image_generation_or_editing": False,
            "video_editing_or_generation": False
        },
        "notes": {
            "music": "Layered procedural instrumental arrangement with melody, harmony, bass and style-dependent percussion; not yet an ML music-generation model.",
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
        "channels": 2,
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
