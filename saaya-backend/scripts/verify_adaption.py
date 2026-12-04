"""Synthetic live smoke test. Prints metadata only; no secrets or evidence excerpts."""
import asyncio
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from dotenv import load_dotenv
from app.config import BACKEND_ROOT
from app.evidence_intelligence import Evidence, Source, adaption_report

load_dotenv(BACKEND_ROOT / ".env")

async def main():
    failed = False
    retrieval_seen = False
    for language, text in (("en", "Please stop following me."), ("hi", "कृपया मेरा पीछा करना बंद करें।"),
                           ("Hinglish", "Please mera peecha karna band karo.")):
        result = await adaption_report(Evidence(kind="video", missingCoverage=True,
            sources=[Source(id="source-01", kind="vision", text="A person walks behind another person.", offsetMs=1000),
                     Source(id="source-02", kind="transcript", text=text, offsetMs=4000)]))
        metadata = result.get("result", {}).get("analysisMetadata", {})
        print(json.dumps({"scenario": language, "status": result["status"],
                          "reason": result.get("reason"), "metadata": metadata}, ensure_ascii=False))
        failed |= result["status"] != "ok"
        retrieval_seen |= metadata.get("retrievalUsed", False)
    print(json.dumps({"allInferenceSucceeded": not failed, "anyRetrievalSucceeded": retrieval_seen}))
    return int(failed or not retrieval_seen)

if __name__ == "__main__":
    sys.exit(asyncio.run(main()))
