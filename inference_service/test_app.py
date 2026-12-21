"""The real models answer for both buildings (run: pytest, from this folder)."""
import json
import os

import pytest
from fastapi.testclient import TestClient

from app import app

HERE = os.path.dirname(os.path.abspath(__file__))
MODELS = ("tft", "wavenet", "bilstm_attention", "bigru_attention", "gru", "lstm")


@pytest.fixture(scope="module")
def client():
    with TestClient(app) as c:
        yield c


def sample(building):
    with open(os.path.join(HERE, f"sample_requests_{building}.json")) as f:
        return json.load(f)[0]


def test_health(client):
    assert client.get("/health").json() == {"status": "ok", "buildings": ["A", "B"]}


@pytest.mark.parametrize("building", ["A", "B"])
@pytest.mark.parametrize("model", MODELS)
def test_predict(client, building, model):
    res = client.post("/predict", json={**sample(building), "model": model})
    assert res.status_code == 200, res.text
    body = res.json()
    low, high = body["interval_90"]
    assert low <= body["predicted_consumption"] <= high
    assert body["prediction_for"] > body["issued_at"]


def test_unknown_model(client):
    assert client.post("/predict", json={**sample("A"), "model": "nope"}).status_code == 404


def test_history_too_short(client):
    req = sample("B")
    req["timestamps"] = req["timestamps"][:3]
    assert client.post("/predict", json=req).status_code == 422
