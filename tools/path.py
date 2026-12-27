"""Пише досягнення «Шляху тіні» та їхні значки зі списку в Path.java. Запуск: python3 tools/path.py"""
import json, pathlib, re, shutil

ROOT = pathlib.Path(__file__).resolve().parent.parent / "src/main"
RES = ROOT / "resources"
code = (ROOT / "java/ua/shadowself/Path.java").read_text()
steps = re.findall(r'^    ([A-Z_]+)\("([^"]+)", (\d+), ([A-Za-z_]+)((?:, "[^"]+")*)\)[,;]', code, re.M)
GOAL = {"FAIR", "CANDLE", "CURIOS", "LAIR", "HERD", "HOME", "ABYSS", "MEMORIES", "RIFT", "STEED", "PREDATOR", "SHARDS", "HEART", "WITHER", "DRAGON", "WARDEN", "GUARDIAN"}
CHALLENGE = {"ECLIPSE", "DEEP", "FIRST", "REBEL", "LORD", "MAX", "ALL_COMBOS", "ALL_AWAKE"}


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n")


out, models = RES / "data/shadowself/advancement/path", RES / "assets/shadowself/models/item/path"
for old in (out, models):
    shutil.rmtree(old, ignore_errors=True)
overrides, sprites = [], []
for i, (name, icon, level, after, keys) in enumerate(steps):
    id = name.lower()
    if icon.startswith("item/"):
        shown = {"id": "shadowself:" + icon[5:]}
    else:
        shown = {"id": "shadowself:sign", "components": {"minecraft:custom_model_data": i}}
        write(models / f"{id}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "shadowself:" + icon}})
        overrides.append({"predicate": {"custom_model_data": i}, "model": "shadowself:item/path/" + id})
        sprites.append({"type": "minecraft:single", "resource": "shadowself:" + icon})
    display = {
        "icon": shown,
        "title": {"translate": f"path.shadowself.{id}"},
        "description": {"translate": f"path.shadowself.{id}.tip", "with": [{"keybind": k, "color": "gold"} for k in re.findall(r'"([^"]+)"', keys)]},
        "frame": "challenge" if name in CHALLENGE else "goal" if name in GOAL else "task",
        "show_toast": True, "announce_to_chat": False, "hidden": False,
    }
    data = {"display": display, "criteria": {"done": {"trigger": "minecraft:impossible"}}, "sends_telemetry_event": False}
    if after == "null":
        display["background"] = "shadowself:textures/gui/path.png"
    else:
        data = {"parent": "shadowself:path/" + after.lower(), **data}
    write(out / f"{id}.json", data)
write(RES / "assets/shadowself/models/item/sign.json",
      {"parent": "minecraft:item/generated", "textures": {"layer0": "shadowself:item/shadow_essence"}, "overrides": overrides})
write(RES / "assets/minecraft/atlases/blocks.json", {"sources": sprites})
print(len(steps), "кроків")
