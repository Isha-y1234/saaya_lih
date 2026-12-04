"""Offline transport tests: no credentials or external services required."""
import asyncio
import json

import httpx
import pytest

from app import evidence_intelligence as ai
from app.config import AdaptionSettings


@pytest.fixture
def harness(monkeypatch):
    monkeypatch.setenv("ADAPTION_API_KEY", "synthetic-test-key")
    for name in ("ADAPTION_API_URL", "ADAPTION_MODEL_ID", "ADAPTION_DATASET_ID", "ADAPTION_TIMEOUT_SECONDS"):
        monkeypatch.delenv(name, raising=False)
    monkeypatch.setenv("ADAPTION_ENABLED", "true")
    monkeypatch.setenv("ADAPTION_RAG_ENABLED", "true")
    original = httpx.AsyncClient

    def setup(handler):
        monkeypatch.setattr(ai.httpx, "AsyncClient", lambda **kwargs: original(
            transport=httpx.MockTransport(handler), **kwargs))
    return setup


def evidence(text="A door opens.", kind="vision", missing=False):
    return ai.Evidence(kind="video", missingCoverage=missing, sources=[
        ai.Source(id="source-01", kind=kind, text=text, offsetMs=1000)])


def report(ev):
    source = ev.sources[0]
    return {"claims": [{"category": "observed" if source.kind == "vision" else "reported",
                        "text": source.text, "sourceId": source.id, "quote": source.text, "offsetMs": source.offsetMs}],
            "uncertainties": ["Coverage is incomplete; no safety conclusion is established."], "abstain": True}


def response(ev, output=None, dataset=AdaptionSettings.dataset_id):
    return {"status": "completed", "output_text": "```json\n" + json.dumps(report(ev)) + "\n```",
            "output": output if output is not None else [{"type": "file_search_call", "status": "completed",
                       "results": [{"file_id": dataset, "score": 0.72, "attributes": {"dataset_id": dataset}}]}],
            "usage": {"input_tokens": 100, "output_tokens": 60, "total_tokens": 160}}


@pytest.mark.parametrize("text,kind", [("A door opens.", "vision"), ("मुझे रास्ता नहीं दिख रहा।", "transcript"),
                                       ("Mujhe raasta nahi dikh raha.", "note")])
def test_contract_grounding_and_languages(harness, text, kind):
    ev = evidence(text, kind, True)
    def handler(req):
        assert str(req.url) == AdaptionSettings.api_url
        payload = json.loads(req.content)
        assert payload["model"] == AdaptionSettings.model_id
        assert payload["tools"] == [{"type": "file_search", "dataset_ids": [AdaptionSettings.dataset_id]}]
        assert payload["tool_choice"] == "auto" and payload["max_output_tokens"] == 2048
        assert all(payload[k] is False for k in ("store", "agentic_memory", "self_improvement"))
        sent = json.loads(payload["input"])
        assert set(sent["evidence"]) == {"kind", "sources", "missingCoverage"}
        return httpx.Response(200, json=response(ev))
    harness(handler)
    result = asyncio.run(ai.adaption_report(ev))
    assert result["status"] == "ok"
    assert result["result"]["groundedReport"] == report(ev)
    meta = result["result"]["analysisMetadata"]
    assert meta["retrievalUsed"] and meta["retrievedExampleCount"] == 1
    assert meta["validationStatus"] == "validated_extractive" and not meta["fallbackUsed"]


@pytest.mark.parametrize("change", ["json", "empty", "source", "quote", "timestamp", "text", "category", "interpretation", "abstain"])
def test_rejects_invalid_or_unsupported_output(harness, change):
    ev = evidence()
    data = response(ev)
    result = report(ev)
    key_values = {"source": ("sourceId", "source-02"), "quote": ("quote", "invented"),
                  "timestamp": ("offsetMs", 2000), "text": ("text", "A crime occurred."),
                  "category": ("category", "criminal"), "interpretation": ("category", "interpretation")}
    if change in key_values:
        key, value = key_values[change]
        result["claims"][0][key] = value
    if change == "abstain": result["abstain"] = "true"
    data["output_text"] = "not json" if change == "json" else "" if change == "empty" else json.dumps(result)
    harness(lambda _: httpx.Response(200, json=data))
    assert asyncio.run(ai.adaption_report(ev))["status"] == "unavailable"


@pytest.mark.parametrize("status,expected", [(401, "unavailable"), (403, "unavailable"), (429, "quota"), (500, "unavailable")])
def test_http_errors_do_not_retry(harness, status, expected):
    calls = []
    def handler(req):
        calls.append(req)
        return httpx.Response(status, json={"error": "provider failure"})
    harness(handler)
    assert asyncio.run(ai.adaption_report(evidence()))["status"] == expected
    assert len(calls) == 1


def test_timeout_and_network_failure(harness):
    for error in (httpx.ReadTimeout("synthetic"), httpx.ConnectError("synthetic")):
        def handler(_): raise error
        harness(handler)
        assert asyncio.run(ai.adaption_report(evidence()))["status"] == "uncertain"


@pytest.mark.parametrize("fail_again", [True, False])
def test_only_one_retrieval_fallback(harness, fail_again):
    ev = evidence()
    calls = []
    def handler(req):
        payload = json.loads(req.content)
        calls.append(payload)
        if len(calls) == 1 or fail_again:
            return httpx.Response(400, json={"error": {"message": "file_search retrieval unavailable"}})
        assert payload["tools"] == [] and payload["tool_choice"] == "none"
        return httpx.Response(200, json=response(ev, output=[]))
    harness(handler)
    result = asyncio.run(ai.adaption_report(ev))
    assert len(calls) == 2
    if fail_again:
        assert result["status"] == "unavailable"
    else:
        meta = result["result"]["analysisMetadata"]
        assert meta["fallbackUsed"] and not meta["retrievalUsed"]


def test_no_search_wrong_dataset_and_incomplete_search_are_not_rag(harness):
    ev = evidence()
    for output in ([], response(ev, dataset="other")["output"],
                   [{"type": "file_search_call", "status": "failed", "results": [{"file_id": AdaptionSettings.dataset_id}]}]):
        harness(lambda _: httpx.Response(200, json=response(ev, output=output)))
        meta = asyncio.run(ai.adaption_report(ev))["result"]["analysisMetadata"]
        assert not meta["retrievalUsed"] and meta["retrievedExampleCount"] == 0


def test_disabled_and_no_rag(harness, monkeypatch):
    monkeypatch.setenv("ADAPTION_ENABLED", "false")
    assert asyncio.run(ai.adaption_report(evidence()))["status"] == "unavailable"
    monkeypatch.setenv("ADAPTION_ENABLED", "true")
    monkeypatch.setenv("ADAPTION_RAG_ENABLED", "false")
    def handler(req):
        body = json.loads(req.content)
        assert body["tools"] == [] and body["tool_choice"] == "none"
        return httpx.Response(200, json=response(evidence(), output=[]))
    harness(handler)
    assert asyncio.run(ai.adaption_report(evidence()))["status"] == "ok"


def test_contradictions_remain_source_linked(harness):
    ev = evidence("The door was open.", "note", True)
    ev.sources.append(ai.Source(id="source-02", kind="transcript", text="The door was closed.", offsetMs=2000))
    target = report(ev)
    target["claims"].append({"category": "reported", "text": "The door was closed.", "quote": "The door was closed.",
                             "sourceId": "source-02", "offsetMs": 2000})
    target["uncertainties"] = ["The statements conflict; the door state is unresolved."]
    data = response(ev)
    data["output_text"] = json.dumps(target)
    harness(lambda _: httpx.Response(200, json=data))
    assert asyncio.run(ai.adaption_report(ev))["result"]["groundedReport"] == target


def test_authenticated_android_route_persists_validated_metadata(harness, client, sign_in):
    _, headers, _ = sign_in("synthetic-adaption-route")
    calls = []
    def handler(req):
        calls.append(req)
        actual = ai.Evidence.model_validate(json.loads(json.loads(req.content)["input"])["evidence"])
        return httpx.Response(200, json=response(actual))
    harness(handler)
    body = {"kind": "report", "consent": True, "synthesisProvider": "adaption", "synthesisConsent": "adaption",
            "context": json.dumps({"kind": "note", "userDescription": "A door opens.", "sources": []})}
    path = "/activity/evidence/local-analysis"
    assert client.get("/activity/evidence/analysis-config", headers=headers).json()["synthesisProvider"] == "adaption"
    first = client.post(path, headers=headers, json=body)
    assert first.status_code == 200 and first.json()["status"] == "ok"
    assert first.json()["result"]["analysisMetadata"]["retrievalUsed"] is True
    assert client.post(path, headers=headers, json=body).json() == first.json()
    assert len(calls) == 1
