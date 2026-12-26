"""Fetch only pinned public files. Inference never invokes the Hub client."""
import hashlib
import os
import shutil
import time
import urllib.request
from pathlib import Path

ROOT = Path(os.getenv("MODEL_DIR", "/models"))
TEXT = "sentence-transformers/all-MiniLM-L6-v2"
VISION = "laion/CLIP-ViT-B-32-laion2B-s34B-b79K"
TEXT_REV = "1110a243fdf4706b3f48f1d95db1a4f5529b4d41"
VISION_REV = "1a25a446712ba5ee05982a381eed697ef9b435cf"
TEXT_DIR = ROOT / TEXT_REV
VISION_DIR = ROOT / VISION_REV
FILES = [
    (TEXT, TEXT_REV, "model.safetensors", "53aa51172d142c89d9012cce15ae4d6cc0ca6895895114379cacb4fab128d9db"),
    (VISION, VISION_REV, "open_clip_model.safetensors", "ac4f8c4b88af6d963118cbf40ad93176d092abbedfcb752601ae1866352656e6"),
    (VISION, VISION_REV, "open_clip_config.json", None),
    *((TEXT, TEXT_REV, name, None) for name in [
        "modules.json", "config.json", "1_Pooling/config.json", "sentence_bert_config.json",
        "tokenizer.json", "tokenizer_config.json", "vocab.txt", "special_tokens_map.json",
        "config_sentence_transformers.json",
    ]),
]


def valid(path, expected):
    if not path.is_file() or not path.stat().st_size:
        return False
    if not expected:
        return True
    with path.open("rb") as src:
        return hashlib.file_digest(src, "sha256").hexdigest() == expected


def prepare():
    for repo, revision, name, checksum in FILES:
        target = ROOT / revision / name
        if valid(target, checksum):
            continue
        target.parent.mkdir(exist_ok=True, parents=True)
        partial = target.with_suffix(target.suffix + ".part")
        for attempt in range(4):
            try:
                print(f"Fetching {repo}/{name}", flush=True)
                offset = partial.stat().st_size if partial.exists() else 0
                url = f"https://huggingface.co/{repo}/resolve/{revision}/{name}"
                headers = {"Range": f"bytes={offset}-"} if offset else {}
                request = urllib.request.Request(url, headers=headers)
                with urllib.request.urlopen(request, timeout=90) as response:
                    with partial.open("ab" if response.status == 206 else "wb") as dst:
                        shutil.copyfileobj(response, dst, 1024 * 1024)
                if not valid(partial, checksum):
                    partial.unlink()
                    raise OSError("Incomplete model file or SHA-256 mismatch")
                partial.replace(target)
                break
            except OSError:
                if attempt == 3:
                    raise
                time.sleep(2 ** attempt)
    print("Model cache verified.", flush=True)


if __name__ == "__main__":
    prepare()
