import logging
import os
import secrets
from contextlib import asynccontextmanager
from threading import BoundedSemaphore, Thread
from time import monotonic
from typing import Literal

from fastapi import FastAPI, Header, HTTPException
from pydantic import BaseModel, ConfigDict, Field
from cache_models import prepare
from encoders import Encoders, InvalidPhoto

def load():
    try:
        prepare()
        app.state.engine = Encoders()
        app.state.models = {"text": app.state.engine.text, "image": app.state.engine.vision}
        app.state.state = "ready"
    except Exception as error:
        app.state.state = "failed"
        logging.error("Model initialization failed (%s). Check the cache with cache_models.py.", type(error).__name__)


@asynccontextmanager
async def lifespan(app):
    if os.getenv("ML_ENABLED", "true").lower() == "true":
        app.state.state = "loading"
        Thread(target=load, daemon=True).start()
    yield


app = FastAPI(title="LostLink ML", version="0.4.0", lifespan=lifespan)
started = monotonic()
app.state.models = {}
app.state.state = "disabled"
slot = BoundedSemaphore(1)


class Health(BaseModel):
    status: Literal["UP"]
    models_loaded: int
    uptime_seconds: float
    inference: str


@app.get("/health")
def health() -> Health:
    return Health(
        status="UP",
        models_loaded=len(app.state.models),
        uptime_seconds=monotonic() - started,
        inference=app.state.state,
    )


class PublicFeatures(BaseModel):
    model_config = ConfigDict(extra="forbid")
    text: str = Field(min_length=1, max_length=2600)
    images: list[str] = Field(max_length=5)


@app.post("/internal/embed", include_in_schema=False)
def embed(body: PublicFeatures, x_ml_key: str = Header(default="")):
    key = os.getenv("ML_SECRET")
    if not key or not secrets.compare_digest(x_ml_key, key):
        raise HTTPException(403)
    if app.state.state != "ready" or not slot.acquire(blocking=False):
        raise HTTPException(503, "Encoder unavailable")
    try:
        if any(len(image) > 7_000_000 for image in body.images):
            raise HTTPException(413)
        return app.state.engine.embed(body.text, body.images)
    except InvalidPhoto:
        raise HTTPException(422, "Invalid report photo") from None
    finally:
        slot.release()
