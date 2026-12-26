import base64
import math
from io import BytesIO

from PIL import Image

from encoders import InvalidPhoto, decode


def sample(colour="navy"):
    out = BytesIO()
    Image.new("RGB", (224, 224), colour).save(out, format="JPEG")
    return base64.b64encode(out.getvalue()).decode()


def test_rejects_corrupt_or_invalid_image():
    import pytest
    with pytest.raises(InvalidPhoto):
        decode("invalid")
    with pytest.raises(InvalidPhoto):
        decode("aW52YWxpZA==")
    assert decode(sample()).size == (224, 224)


def probe():
    from encoders import Encoders
    engine = Encoders()
    data = engine.embed("Blue canvas backpack", [sample(), sample()])
    for label, vector in [("text", data["text"]), ("vision", data["images"][0])]:
        size = math.sqrt(sum(x*x for x in vector))
        print(label, "dimension", len(vector), "norm", size, flush=True)
        assert math.isclose(size, 1, abs_tol=1e-5)
    assert data["images"][0] == data["images"][1]
    assert len(data["text"]) == 384 and len(data["images"][0]) == 512
    other = engine.embed("wireless earbuds", [sample("yellow")])
    assert sum(x*y for x, y in zip(data["images"][0], other["images"][0])) < 0.999
    assert sum(x*y for x, y in zip(data["text"], other["text"])) < 0.95


if __name__ == "__main__":
    probe()
