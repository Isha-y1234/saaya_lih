"""Run an isolated local emulator backend; never use the .env database or storage."""
import os
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from dotenv import load_dotenv
from app.config import BACKEND_ROOT


def main():
    load_dotenv(BACKEND_ROOT / ".env")
    os.environ.update({
        "MONGODB_URI": "mongodb://127.0.0.1:27017",
        "MONGODB_DATABASE": "saaya_emulator_adaption",
        "FIREBASE_SERVICE_ACCOUNT_FILE": "",
        "LIVEKIT_URL": "", "LIVEKIT_API_KEY": "", "LIVEKIT_API_SECRET": "",
        "B2_ENDPOINT_URL": "", "B2_APPLICATION_KEY_ID": "", "B2_APPLICATION_KEY": "",
    })
    print("Emulator backend: local MongoDB / saaya_emulator_adaption; FCM, LiveKit and B2 disabled.")
    from app import analysis, evidence_intelligence
    provider = evidence_intelligence.preferred_provider()
    if provider != "adaption":
        raise RuntimeError("Local Adaption testing requires valid ADAPTION configuration; refusing a Cloudflare synthesis fallback")
    try:
        analysis.cloud_configuration()
        extraction = "configured (shared Worker/AI quota; synthetic derived media only)"
    except Exception:
        extraction = "NOT configured: notes work; media extraction requires existing Worker credentials and verification flags"
    print("Synthesis: Adaption; Cloudflare extraction: " + extraction)
    print("Google authentication remains enabled. Test accounts and synthetic evidence only.")
    import uvicorn
    uvicorn.run("app.main:app", host="127.0.0.1", port=8000)


if __name__ == "__main__":
    main()
