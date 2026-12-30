import os
import math
import wave
import struct
import secrets
from pathlib import Path
from uuid import UUID, uuid4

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
                   allow_methods=["GET", "POST", "DELETE"], allow_headers=["*"])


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
    """Render an original, evolving multi-instrument procedural stereo arrangement."""
    import random
    sample_rate = 22050
    total = sample_rate * req.duration_seconds
    beat = 60.0 / req.bpm
    bar_len = beat * 4
    # Each style has a distinct harmonic color and arrangement density.
    progressions = {
        "ambient": [220.00, 174.61, 196.00, 146.83],
        "cinematic": [146.83, 196.00, 220.00, 174.61],
        "electronic": [110.00, 130.81, 164.81, 146.83],
        "lofi": [130.81, 110.00, 146.83, 123.47],
    }
    roots = progressions[req.style]
    rng = random.Random(f"{req.title}|{req.style}|{req.bpm}|{req.duration_seconds}")
    scale = [0, 2, 3, 5, 7, 10, 12, 14, 15, 17]
    # Compose a fresh phrase for each four-bar section; repeated motifs retain coherence.
    phrases = []
    for section in range(max(1, (req.duration_seconds * req.bpm // 240) + 2)):
        phrase = [rng.choice([0, 2, 3, 4, 6, 7, 8]) for _ in range(16)]
        phrases.append(phrase)
    sample_bytes = bytearray()

    def env(x, attack, decay):
        if x < 0 or x > decay:
            return 0.0
        return min(1.0, x / max(attack, 0.001)) * math.exp(-x / max(decay * 0.72, 0.001))

    def tone(freq, t, bright=False):
        p = 2.0 * math.pi * freq * t
        if bright:
            return math.sin(p) + 0.30 * math.sin(2*p) + 0.10 * math.sin(3*p)
        return math.sin(p) + 0.16 * math.sin(2*p)

    with wave.open(str(destination), "wb") as out:
        out.setnchannels(2)
        out.setsampwidth(2)
        out.setframerate(sample_rate)
        for i in range(total):
            t = i / sample_rate
            bar = int(t / bar_len)
            beat_pos = (t % bar_len) / beat
            beat_index = int(beat_pos)
            beat_phase = t % beat
            root = roots[bar % len(roots)]
            section = min(len(phrases)-1, int(bar / 4))
            step_len = beat / 2
            step = int((t % bar_len) / step_len)
            step_phase = t % step_len
            phrase = phrases[section]
            note_index = phrase[(bar % 4 * 4 + step) % 16]
            melody_freq = root * (2 ** (scale[note_index] / 12.0))
            fade_in = min(1.0, t / 1.1)
            fade_out = min(1.0, max(0.0, (req.duration_seconds - t) / 2.0))
            breathe = 0.78 + 0.22 * math.sin(2 * math.pi * 0.075 * t)

            # Warm chord bed with changing voicings and slow stereo movement.
            chord_step = [0, 3, 5, 2][bar % 4]
            third = root * (2 ** ((3 if chord_step in (0, 3) else 4) / 12.0))
            fifth = root * 1.5
            pad = (tone(root, t) + 0.72*tone(third, t) + 0.48*tone(fifth, t)) * 0.075 * breathe

            # Plucked lead with note-specific attack and phrase rests.
            melodic_gate = 0.0 if (step in (3, 7) and req.style in ("ambient", "cinematic")) else 1.0
            melody = tone(melody_freq, step_phase, True) * env(step_phase, 0.012, step_len*0.92) * 0.19 * melodic_gate
            # A quiet high arpeggio adds motion without crowding the lead.
            arp_freq = root * 2.0 * (2 ** (scale[(note_index + 2) % len(scale)] / 12.0))
            arp = tone(arp_freq, step_phase, True) * env(step_phase, 0.006, step_len*0.55) * 0.035
            if req.style == "ambient":
                melody *= 0.62
                arp *= 0.45

            # Sub-bass follows the root, with a gentle transient on downbeats.
            bass_freq = root / 2.0
            bass = math.sin(2*math.pi*bass_freq*t) * (0.105 + (0.025 if beat_index == 0 else 0.0))

            drums = 0.0
            if req.style in ("electronic", "lofi"):
                if beat_phase < 0.20:
                    kick_f = 48.0 + 72.0 * math.exp(-beat_phase * 19.0)
                    drums += math.sin(2*math.pi*kick_f*beat_phase) * 0.24 * math.exp(-beat_phase*18.0)
                if beat_index in (1, 3) and beat_phase < 0.13:
                    snare = math.sin(2*math.pi*1831*t) * math.sin(2*math.pi*997*t)
                    drums += snare * 0.07 * math.exp(-beat_phase*30.0)
                if beat_phase < 0.028:
                    hat = math.sin(2*math.pi*6131*t) * math.sin(2*math.pi*3911*t)
                    drums += hat * (0.018 if req.style == "lofi" else 0.03) * math.exp(-beat_phase*95.0)
            elif req.style == "cinematic":
                swell = max(0.0, math.sin(math.pi * (t % (bar_len*2)) / (bar_len*2)))
                drums += math.sin(2*math.pi*(root*0.5)*t) * swell * 0.055

            # Arrangement arc: thinner intro, full middle, gentle outro.
            intro = min(1.0, 0.35 + t / max(1.0, bar_len*1.5))
            outro = min(1.0, 0.35 + max(0.0, req.duration_seconds-t) / max(1.0, bar_len*1.5))
            lead_mix = melody + arp
            left = (pad*0.95 + lead_mix*0.78 + bass + drums*0.88) * intro * outro
            right = (pad*0.88 + lead_mix*0.98 + bass + drums*0.76) * intro * outro
            # Slow stereo drift on the pad creates width without phase inversion.
            pan = 0.08 * math.sin(2*math.pi*0.035*t)
            left += pad * pan
            right -= pad * pan
            left *= fade_in * fade_out
            right *= fade_in * fade_out
            left = max(-0.92, min(0.92, left))
            right = max(-0.92, min(0.92, right))
            sample_bytes.extend(struct.pack("<hh", int(left*32767), int(right*32767)))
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


@app.delete("/v1/audio/samples/{sample_id}")
def delete_audio_sample(sample_id: str, x_api_key: str | None = Header(default=None)):
    """Delete one previously uploaded voice sample using the same API key."""
    require_api_key(x_api_key)
    try:
        safe_id = str(UUID(sample_id))
    except (ValueError, TypeError, AttributeError):
        raise HTTPException(status_code=400, detail="Invalid sample id.")
    matches = list(AUDIO_DIR.glob(f"{safe_id}.*"))
    if not matches:
        raise HTTPException(status_code=404, detail="Audio sample not found.")
    removed = 0
    for target in matches:
        if target.is_file():
            target.unlink()
            removed += 1
    if not removed:
        raise HTTPException(status_code=404, detail="Audio sample not found.")
    return {"sample_id": safe_id, "status": "deleted"}
