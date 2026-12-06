import json
from io import BytesIO

from fastapi.testclient import TestClient
from PIL import Image, ImageDraw

from app.main import app


def _make_sample_ingredients_jpeg() -> bytes:
    img = Image.new("RGB", (640, 480), (245, 240, 232))
    draw = ImageDraw.Draw(img)
    # Red tomato circle + yellow egg oval
    draw.ellipse((110, 120, 290, 300), fill=(215, 45, 38))
    draw.rectangle((192, 100, 208, 128), fill=(48, 130, 56))
    draw.ellipse((350, 140, 510, 310), fill=(242, 208, 130))
    buf = BytesIO()
    img.save(buf, format="JPEG", quality=85)
    return buf.getvalue()


def main():
    client = TestClient(app)

    # 1. healthz
    h = client.get("/healthz")
    assert h.status_code == 200, h.text
    print("[1/4] /healthz OK:", h.json())

    # 2. recognize
    img_bytes = _make_sample_ingredients_jpeg()
    r_img = client.post(
        "/api/v1/ingredients/recognize",
        files={"image": ("sample.jpg", img_bytes, "image/jpeg")},
    )
    assert r_img.status_code == 200, r_img.text
    print("[2/4] /recognize OK:", json.dumps(r_img.json(), ensure_ascii=False))

    # 3. recommend
    rec_req = {
        "ingredients": [
            {"name": "鸡蛋", "amount": "3个"},
            {"name": "西红柿", "amount": "2个"},
        ],
        "profile": {
            "allergens": ["花生"],
            "excluded_foods": ["香菜"],
            "spice_level": "微辣",
            "cuisines": ["家常菜"],
            "goals": ["高蛋白"],
            "equipment": ["炒锅"],
            "max_minutes": 20,
        },
    }
    r_rec = client.post("/api/v1/recipes/recommend", json=rec_req)
    assert r_rec.status_code == 200, r_rec.text
    rec_json = r_rec.json()
    assert 1 <= len(rec_json["recipes"]) <= 3
    first_recipe = rec_json["recipes"][0]
    print(f"[3/4] /recommend OK: {len(rec_json['recipes'])} recipes, top={first_recipe['title']} ({first_recipe['match_percent']}%)")

    # 4. stream ask
    ask_req = {
        "question": "西红柿炒蛋先炒鸡蛋还是先炒西红柿？一句话回答。",
        "recipe": first_recipe,
        "step_id": 1,
        "history": [],
        "profile": rec_req["profile"],
    }
    deltas = []
    done_seen = False
    with client.stream("POST", "/api/v1/chef/ask/stream", json=ask_req) as resp:
        assert resp.status_code == 200
        ev = ""
        for line in resp.iter_lines():
            if not line:
                continue
            if line.startswith("event:"):
                ev = line[6:].strip()
            elif line.startswith("data:"):
                data = json.loads(line[5:].strip())
                if ev == "delta":
                    deltas.append(data["text"])
                elif ev == "done":
                    done_seen = True
                elif ev == "error":
                    raise RuntimeError(f"stream error: {data}")
    assert done_seen, "missing done event"
    full_text = "".join(deltas)
    assert len(full_text) > 0
    print("[4/4] /chef/ask/stream OK:", full_text)


if __name__ == "__main__":
    main()
