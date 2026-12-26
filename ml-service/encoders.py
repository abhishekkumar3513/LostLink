"""Offline CPU encoders. No database or object storage credentials."""
import base64
import binascii
import json
import os
from io import BytesIO
from threading import Lock

from cache_models import TEXT, TEXT_DIR, TEXT_REV, VISION, VISION_DIR, VISION_REV


class InvalidPhoto(ValueError):
    pass


def decode(encoded):
    from PIL import Image
    try:
        with Image.open(BytesIO(base64.b64decode(encoded, validate=True)), formats=("JPEG",)) as im:
            if max(im.size) > 1600:
                raise InvalidPhoto()
            return im.convert("RGB")
    except (OSError, ValueError, binascii.Error, Image.DecompressionBombError) as exc:
        raise InvalidPhoto() from exc


class Encoders:
    def __init__(self):
        import torch
        from open_clip.transform import image_transform
        from open_clip.transformer import VisionTransformer
        from safetensors import safe_open
        from sentence_transformers import SentenceTransformer

        self.lock = Lock()
        self.device = os.getenv("ML_DEVICE", "cpu")
        if self.device not in ("cpu", "cuda"):
            raise ValueError("Unsupported inference device")
        self.text = SentenceTransformer(str(TEXT_DIR), device=self.device, local_files_only=True)
        self.text.eval()
        config = json.loads((VISION_DIR / "open_clip_config.json").read_text())
        cfg = config["model_cfg"]["vision_cfg"]
        # Construct only the image tower. Avoid allocating random weights or CLIP's text tower.
        with torch.device("meta"):
            vision = VisionTransformer(**cfg, heads=cfg["width"] // 64, mlp_ratio=4.0,
                                       output_dim=config["model_cfg"]["embed_dim"])
        with safe_open(VISION_DIR / "open_clip_model.safetensors", framework="pt") as src:
            weights = {k.removeprefix("visual."): src.get_tensor(k)
                       for k in src.keys() if k.startswith("visual.")}
        vision.load_state_dict(weights, strict=True, assign=True)
        self.vision = vision.to(self.device).eval()
        self.transform = image_transform(cfg["image_size"], is_train=False, **config["preprocess_cfg"])

    def embed(self, text, images):
        import torch
        from torch.nn.functional import normalize

        with self.lock, torch.inference_mode():
            sentence = self.text.encode(text, normalize_embeddings=True, show_progress_bar=False)
            photos = []
            for encoded in images:
                sample = self.transform(decode(encoded)).unsqueeze(0).to(self.device)
                photos.append(normalize(self.vision(sample).float(), dim=1)[0].cpu().tolist())
            return {"text": sentence.tolist(), "images": photos,
                    "textModel": f"{TEXT}@{TEXT_REV}", "imageModel": f"{VISION}@{VISION_REV}"}
