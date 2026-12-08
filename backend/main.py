"""
Optional FastAPI OpenAI-compatible proxy for ChessVision AI.
Allows keeping LLM API keys on a trusted backend server rather than inside the Android app.
Point the Android app's Settings -> AI Base URL to http://<server-ip>:8000/v1 (or http://10.0.2.2:8000/v1 on Android Emulator).
"""
import os
from typing import List, Optional
from fastapi import FastAPI, HTTPException
from openai import OpenAI
from pydantic import BaseModel

app = FastAPI(title="ChessVision AI Coach Backend", version="1.0.0")


class ChatMessage(BaseModel):
    role: str
    content: str


class ChatCompletionPayload(BaseModel):
    model: str = "gpt-4o-mini"
    messages: List[ChatMessage]
    temperature: Optional[float] = 0.25
    max_tokens: Optional[int] = 900


@app.get("/health")
def health():
    return {
        "status": "ok",
        "openai_key_configured": bool(os.getenv("OPENAI_API_KEY")),
    }


@app.post("/v1/chat/completions")
def chat_completions(payload: ChatCompletionPayload):
    api_key = os.getenv("OPENAI_API_KEY")
    if not api_key:
        raise HTTPException(
            status_code=503,
            detail="OPENAI_API_KEY environment variable is not configured on the backend server.",
        )
    base_url = os.getenv("OPENAI_BASE_URL", "https://api.openai.com/v1")
    client = OpenAI(api_key=api_key, base_url=base_url)

    try:
        completion = client.chat.completions.create(
            model=payload.model,
            messages=[{"role": m.role, "content": m.content} for m in payload.messages],
            temperature=payload.temperature,
            max_tokens=payload.max_tokens,
        )
        return {
            "id": completion.id,
            "choices": [
                {
                    "index": 0,
                    "message": {
                        "role": "assistant",
                        "content": completion.choices[0].message.content or "",
                    },
                }
            ],
        }
    except Exception as exc:
        raise HTTPException(status_code=502, detail=str(exc)) from exc
