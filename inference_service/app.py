"""EnergyTwin Smart - ai-inference service (FastAPI), deep learning models only.

POST /predict   body: {building_id: "A"|"B", model: "tft"|"wavenet"|"bilstm_attention"|"bigru_attention"|"gru"|"lstm", timestamps: [...], history: {column: [...]}}
                history = past raw observations (oldest first), at least one week + 1 step.
GET  /health, GET /models (with the test accuracy and interval coverage measured at training time)
Run: python -m uvicorn app:app --port 8000   (from this folder)
"""
import hashlib
import json
import os
import time
from datetime import timedelta
from typing import Dict, List

import numpy as np
import pandas as pd
import torch
from fastapi import FastAPI, HTTPException
from pydantic import BaseModel

from dl_models import BiGRUAttnReg, BiLSTMAttnReg, OptimizedGRU, OptimizedLSTM, TFTReg, WaveNetReg

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MODELS = os.path.join(ROOT, "models")
SEEDS = (42, 7, 123)  # three networks per model, trained with different seeds; their predictions are averaged
BUILD = {
    "tft": lambda nf, yc: TFTReg(nf, yc, 15, d_model=64, nhead=4, dropout=0.25),  # Temporal Fusion Transformer (default)
    "wavenet": lambda nf, yc: WaveNetReg(nf, yc, 15, channels=64, dropout=0.25),
    "bilstm_attention": lambda nf, yc: BiLSTMAttnReg(nf, yc, 15, hidden=64, dropout=0.30),
    "bigru_attention": lambda nf, yc: BiGRUAttnReg(nf, yc, 15, hidden=64),
    "gru": lambda nf, yc: OptimizedGRU(nf, yc),
    "lstm": lambda nf, yc: OptimizedLSTM(nf, yc),
}

app = FastAPI(title="EnergyTwin ai-inference", version="2.0")
REG = {}


class PredictRequest(BaseModel):
    building_id: str
    model: str = "tft"
    timestamps: List[str]
    history: Dict[str, List[float]]


class PredictResponse(BaseModel):
    building_id: str
    model: str
    model_version: str
    issued_at: str
    prediction_for: str
    horizon_minutes: int
    predicted_consumption: float
    unit: str
    interval_90: List[float]
    alert_threshold: float
    alert: bool
    latency_ms: float


@app.on_event("startup")
def load():
    for key in ("A", "B"):
        info = json.load(open(os.path.join(MODELS, f"{key}.json")))
        meta = info["meta"]
        entry = {"meta": meta, "results": info["results"], "models": {}}
        for slug, build in BUILD.items():
            nets, digest = [], hashlib.sha256()
            for seed in SEEDS:
                path = os.path.join(MODELS, f"{key}_{slug}_{seed}.pt")
                net = build(len(meta["channels"]), meta["y_col"])
                net.load_state_dict(torch.load(path, map_location="cpu", weights_only=True))
                nets.append(net.eval())
                digest.update(open(path, "rb").read())
            entry["models"][slug] = {"nets": nets, "version": f"{key}-{slug}-{digest.hexdigest()[:10]}"}
        REG[key] = entry


def steps_needed(meta):
    """One week of history (for the 'same time last week' input) plus the current step."""
    return 168 * max(1, 60 // meta["step_minutes"]) + 1


def inputs(meta, req: PredictRequest):
    """Rebuild exactly the inputs used in training: a scaled window and 15 summary values."""
    n = steps_needed(meta)
    ts = pd.to_datetime(req.timestamps[-n:])
    df = pd.DataFrame({k: np.asarray(v[-n:], float) for k, v in req.history.items()}, index=ts)
    if meta["target"] not in df.columns:  # a CSV with a plain "value" column
        df = df.rename(columns={"value": meta["target"]})
    if meta["target"] not in df.columns:
        raise HTTPException(422, f"missing variables in history: ['{meta['target']}']")
    df["y_feat"] = np.log1p(np.clip(df[meta["target"]], 0, None))
    minute = ts.hour * 60 + ts.minute
    calendar = [("hour", minute, 1440.0) if meta["step_minutes"] == 10 else ("hour", ts.hour, 24.0),
                ("dow", ts.dayofweek, 7.0), ("doy", ts.dayofyear, 365.25)]
    for name, value, period in calendar:
        df[f"{name}_sin"] = np.sin(2 * np.pi * value / period)
        df[f"{name}_cos"] = np.cos(2 * np.pi * value / period)
    channels = meta["channels"]  # only the columns the network really reads (house A: the load and the calendar)
    missing = [f for f in channels if f not in df.columns]
    if missing:
        raise HTTPException(422, f"missing variables in history: {missing}")

    cols = [meta["features"].index(c) for c in channels]
    X = (df[channels].to_numpy("float64") - np.asarray(meta["mean"])[cols]) / np.asarray(meta["scale"])[cols]
    y = ((df["y_feat"].to_numpy("float64") - meta["y_mean"]) / meta["y_std"]).astype("float32")
    X[:, channels.index("y_feat")] = y
    seq = X[-meta["W"]:].astype("float32")

    w = seq[:, meta["y_col"]]
    sph = max(1, 60 // meta["step_minutes"])
    now, day, two_days, week = y[-1], y[-1 - 24 * sph], y[-1 - 48 * sph], y[-1 - 168 * sph]
    stats = np.array([w.mean(), w.std(), w.min(), w.max(), w[-1] - w[0], np.abs(np.diff(w)).mean(), w[-1] - w[-2],
                      np.quantile(w, 0.90), day, two_days, week, w[-6:].mean(), w[-6:].std(), now - day, now - week],
                     dtype="float32")
    return torch.from_numpy(seq[None]), torch.from_numpy(stats[None]), ts[-1]


@app.get("/health")
def health():
    return {"status": "ok", "buildings": list(REG)}


@app.get("/models")
def models():
    return {k: {slug: {"version": m["version"], "history_needed": steps_needed(e["meta"]),
                       "test_mae": e["results"][slug]["test_MAE"], "coverage_90": e["results"][slug]["coverage_90"]}
                for slug, m in e["models"].items()} for k, e in REG.items()}


@app.post("/predict", response_model=PredictResponse)
def predict(req: PredictRequest):
    t0 = time.perf_counter()
    if req.building_id not in REG:
        raise HTTPException(404, "unknown building")
    entry = REG[req.building_id]
    if req.model not in entry["models"]:
        raise HTTPException(404, "unknown model")
    meta, model = entry["meta"], entry["models"][req.model]
    if len(req.timestamps) < steps_needed(meta):
        raise HTTPException(422, f"history must contain at least {steps_needed(meta)} steps (one week)")

    seq, stats, last = inputs(meta, req)

    def original_unit(z):
        return float(max(np.expm1(z * meta["y_std"] + meta["y_mean"]), 0.0))

    with torch.no_grad():
        outputs = [original_unit(float(net(seq, stats))) for net in model["nets"]]
    pred = float(np.mean(outputs))
    z = (np.log1p(pred) - meta["y_mean"]) / meta["y_std"]
    nxt = last + timedelta(minutes=meta["step_minutes"])
    q = entry["results"][req.model]["q"][str(nxt.hour)]  # 90 % conformal margin for this hour of the day
    return PredictResponse(building_id=req.building_id, model=req.model, model_version=model["version"],
                           issued_at=last.isoformat(), prediction_for=nxt.isoformat(), horizon_minutes=meta["step_minutes"],
                           predicted_consumption=pred, unit=meta["unit"], interval_90=[original_unit(z - q), original_unit(z + q)],
                           alert_threshold=meta["q95"], alert=pred > meta["q95"], latency_ms=1000 * (time.perf_counter() - t0))
