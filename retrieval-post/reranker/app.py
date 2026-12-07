from contextlib import asynccontextmanager
from threading import Lock

from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, Field

from transformers import (
    AutoModelForSequenceClassification,
    AutoTokenizer
)

from huggingface_hub import hf_hub_download
from tokenizers import Tokenizer

import torch
import os
import math


MODEL = "cross-encoder/ms-marco-MiniLM-L6-v2"

REVISION = (
    "f130f2b05c9b70e021b4833afe43c6993e2c7563"
)

TOKENIZER = "Xenova/llama3-tokenizer"

TOKENIZER_REVISION = (
    "72bff9ee09897a16b3b4b2b9995fecb0bfa7dbe6"
)

lock = Lock()


@asynccontextmanager
async def lifespan(app: FastAPI):

    torch.set_num_threads(
        max(1, int(os.getenv("TORCH_THREADS", "2")))
    )

    app.state.encoder_tokenizer = (
        AutoTokenizer.from_pretrained(
            MODEL,
            revision=REVISION,
            trust_remote_code=False
        )
    )

    app.state.model = (
        AutoModelForSequenceClassification
        .from_pretrained(
            MODEL,
            revision=REVISION,
            use_safetensors=True,
            trust_remote_code=False
        )
        .eval()
    )

    tokenizer_path = hf_hub_download(
        TOKENIZER,
        "tokenizer.json",
        revision=TOKENIZER_REVISION
    )

    app.state.context_tokenizer = (
        Tokenizer.from_file(tokenizer_path)
    )

    yield


app = FastAPI(
    title="EduPulse Cross Encoder",
    lifespan=lifespan
)


class ScoreRequest(BaseModel):

    query: str = Field(
        min_length=1,
        max_length=4096
    )

    passages: list[str] = Field(
        min_length=1,
        max_length=100
    )


class TokenRequest(BaseModel):

    text: str = Field(max_length=1000000)


@app.get("/health")
def health():

    return {
        "status": "UP",
        "modelVersion": f"{MODEL}@{REVISION}"
    }


@app.post("/score")
def score(request: ScoreRequest):

    if any(
        len(p) > 100000
        for p in request.passages
    ):

        raise HTTPException(
            400,
            "Passage too long"
        )

    scores = []

    with lock, torch.inference_mode():

        for i in range(
            0, len(request.passages), 8
        ):

            passages = request.passages[i:i+8]

            encoded = (
                app.state.encoder_tokenizer(
                    [request.query] * len(passages),
                    passages,
                    padding=True,
                    truncation=True,
                    max_length=512,
                    return_tensors="pt"
                )
            )

            logits = (
                app.state.model(**encoded)
                .logits
                .reshape(-1)
                .tolist()
            )

            scores.extend(float(x) for x in logits)

    if not all(
        math.isfinite(x) for x in scores
    ):

        raise HTTPException(
            500,
            "Non-finite score"
        )

    return {
        "scores": scores,
        "modelVersion": f"{MODEL}@{REVISION}"
    }


@app.post("/tokens")
def count_tokens(request: TokenRequest):

    tokens = (
        app.state.context_tokenizer
        .encode(
            request.text,
            add_special_tokens=False
        )
        .ids
    )

    return {
        "tokenCount": len(tokens),
        "tokenizer": (
            f"{TOKENIZER}@{TOKENIZER_REVISION}"
        )
    }