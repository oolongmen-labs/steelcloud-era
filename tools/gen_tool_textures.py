#!/usr/bin/env python3
"""生成六套材料的武器与工具资源：贴图、物品模型、合成配方、语言键。

六套材料（与盔甲一致，另加工业线的钢与烧钢）：
    bamboo_fiber / bamboo_alloy / aluminum_alloy / quartz / steel / scorched_steel
五件工具：sword / pickaxe / axe / shovel / hoe

物品注册在 `steelcloud` 命名空间（见 ToolItems.java），所以：
    贴图 → assets/steelcloud-survival/textures/item/<name>.png
    模型 → assets/steelcloud/models/item/<name>.json
    配方 → data/steelcloud/recipes/<name>.json
语言键加进 assets/steelcloud-survival/lang/{zh_cn,en_us}.json（追加，不覆盖已有条目）。

用法：
    python3 tools/gen_tool_textures.py
"""
from __future__ import annotations

import json
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
SURVIVAL = ROOT / "steelcloud-survival/src/main/resources"
TEX_DIR = SURVIVAL / "assets/steelcloud-survival/textures/item"
MODEL_DIR = SURVIVAL / "assets/steelcloud/models/item"
RECIPE_DIR = SURVIVAL / "data/steelcloud/recipes"
LANG_DIR = SURVIVAL / "assets/steelcloud-survival/lang"

# 材质调色板：亮 / 主 / 暗
PALETTES = {
    "bamboo_fiber":   {"zh": "竹纤维",   "en": "Bamboo Fiber",   "light": (214, 200, 146), "base": (176, 160, 104), "dark": (128, 114, 70)},
    "bamboo_alloy":   {"zh": "竹合金",   "en": "Bamboo Alloy",   "light": (200, 220, 168), "base": (150, 176, 118), "dark": (104, 128, 78)},
    "aluminum_alloy": {"zh": "铝合金",   "en": "Aluminum Alloy", "light": (232, 238, 246), "base": (188, 196, 208), "dark": (136, 146, 160)},
    "quartz":         {"zh": "石英",     "en": "Quartz",         "light": (248, 240, 250), "base": (214, 200, 224), "dark": (166, 150, 180)},
    "steel":          {"zh": "钢",       "en": "Steel",          "light": (176, 184, 194), "base": (134, 142, 152), "dark": (88, 94, 104)},
    "scorched_steel": {"zh": "烧钢",     "en": "Scorched Steel", "light": (128, 110, 96),  "base": (92, 76, 66),    "dark": (58, 46, 40)},
}

WOOD = (126, 90, 54)
WOOD_DARK = (90, 62, 36)

KINDS = {
    "sword":   {"zh": "剑", "en": "Sword"},
    "pickaxe": {"zh": "镐", "en": "Pickaxe"},
    "axe":     {"zh": "斧", "en": "Axe"},
    "shovel":  {"zh": "锹", "en": "Shovel"},
    "hoe":     {"zh": "锄", "en": "Hoe"},
}


class Canvas:
    def __init__(self) -> None:
        self.img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        self.px = self.img.load()

    def put(self, x: int, y: int, color) -> None:
        if 0 <= x < 16 and 0 <= y < 16:
            self.px[x, y] = tuple(color) + (255,)

    def rect(self, x0: int, y0: int, x1: int, y1: int, color) -> None:
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                self.put(x, y, color)


def wood_handle(c: Canvas, x: int = 7, top: int = 5, bottom: int = 14) -> None:
    """竖直握柄，右侧一列加深做立体感。"""
    c.rect(x, top, x + 1, bottom, WOOD)
    c.rect(x + 1, top, x + 1, bottom, WOOD_DARK)


def draw_sword(c: Canvas, p) -> None:
    # 竖直剑身：中间两列主色，左列提亮，右列压暗
    c.rect(7, 1, 8, 9, p["base"])
    c.rect(7, 1, 7, 9, p["light"])
    c.rect(8, 1, 8, 9, p["dark"])
    c.put(7, 0, p["light"])
    c.put(8, 0, p["base"])
    # 护手
    c.rect(4, 10, 11, 10, p["dark"])
    c.rect(5, 10, 10, 10, p["base"])
    # 握柄与柄头
    wood_handle(c, x=7, top=11, bottom=14)
    c.rect(6, 15, 9, 15, p["dark"])


def draw_pickaxe(c: Canvas, p) -> None:
    # 镐头：两端上翘的横梁，中间向下收，读起来才像镐而不是一根杠
    c.rect(2, 2, 13, 3, p["base"])
    c.rect(2, 2, 13, 2, p["light"])
    c.rect(3, 1, 4, 1, p["light"])
    c.rect(11, 1, 12, 1, p["light"])
    c.rect(2, 4, 3, 4, p["dark"])
    c.rect(12, 4, 13, 4, p["dark"])
    c.put(1, 3, p["dark"])
    c.put(14, 3, p["dark"])
    wood_handle(c, x=7, top=4, bottom=14)


def draw_axe(c: Canvas, p) -> None:
    # 斧刃：贴在握柄右侧的透镜形（中间厚、上下收），外缘是刃口
    rows = {1: (10, 11), 2: (9, 12), 3: (8, 12), 4: (8, 12), 5: (8, 12), 6: (8, 12),
            7: (9, 12), 8: (10, 11)}
    for y, (x0, x1) in rows.items():
        c.rect(x0, y, x1, y, p["base"])
        c.put(x0, y, p["light"])
        c.put(x1, y, p["dark"])
    # 与握柄相连的颈部
    c.rect(7, 3, 7, 6, p["base"])
    wood_handle(c, x=5, top=3, bottom=14)


def draw_shovel(c: Canvas, p) -> None:
    # 铲头
    c.rect(6, 1, 10, 5, p["base"])
    c.rect(6, 1, 6, 5, p["light"])
    c.rect(10, 1, 10, 5, p["dark"])
    c.rect(7, 0, 9, 0, p["base"])
    c.put(6, 0, p["light"])
    c.put(10, 0, p["dark"])
    wood_handle(c, x=7, top=6, bottom=14)


def draw_hoe(c: Canvas, p) -> None:
    # 锄头：横梁 + 短竖刀
    c.rect(4, 2, 12, 3, p["base"])
    c.rect(4, 2, 12, 2, p["light"])
    c.rect(4, 3, 4, 5, p["base"])
    c.put(12, 3, p["dark"])
    wood_handle(c, x=7, top=4, bottom=14)


DRAW = {
    "sword": draw_sword,
    "pickaxe": draw_pickaxe,
    "axe": draw_axe,
    "shovel": draw_shovel,
    "hoe": draw_hoe,
}

# 合成配方模板：X = 材料
PATTERNS = {
    "sword":   (["X", "X", "S"], {"X": "MAT", "S": "minecraft:stick"}),
    "pickaxe": (["XXX", " S ", " S "], {"X": "MAT", "S": "minecraft:stick"}),
    "axe":     (["XX", "XS", " S"], {"X": "MAT", "S": "minecraft:stick"}),
    "shovel":  (["X", "S", "S"], {"X": "MAT", "S": "minecraft:stick"}),
    "hoe":     (["XX", " S", " S"], {"X": "MAT", "S": "minecraft:stick"}),
}

MATERIAL_ITEM = {
    "bamboo_fiber": "steelcloud:bamboo_fiber",
    "bamboo_alloy": "steelcloud:bamboo_alloy_ingot",
    "aluminum_alloy": "steelcloud:aluminum_alloy_ingot",
    "quartz": "minecraft:quartz",
    "steel": "steelcloud:steel_ingot",
    "scorched_steel": "steelcloud:scorched_steel_ingot",
}


def main() -> None:
    for directory in (TEX_DIR, MODEL_DIR, RECIPE_DIR, LANG_DIR):
        directory.mkdir(parents=True, exist_ok=True)

    zh, en = {}, {}
    for material, palette in PALETTES.items():
        for kind, meta in KINDS.items():
            name = f"{material}_{kind}"
            canvas = Canvas()
            DRAW[kind](canvas, palette)
            canvas.img.save(TEX_DIR / f"{name}.png")

            (MODEL_DIR / f"{name}.json").write_text(json.dumps({
                "parent": "minecraft:item/generated",
                "textures": {"layer0": f"steelcloud-survival:item/{name}"},
            }, indent=2) + "\n", encoding="utf-8")

            pattern, keys = PATTERNS[kind]
            key_map = {}
            for symbol, ref in keys.items():
                key_map[symbol] = {"item": MATERIAL_ITEM[material] if ref == "MAT" else ref}
            (RECIPE_DIR / f"{name}.json").write_text(json.dumps({
                "type": "minecraft:crafting_shaped",
                "pattern": pattern,
                "key": key_map,
                "result": {"item": f"steelcloud:{name}", "count": 1},
            }, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

            zh[f"item.steelcloud.{name}"] = f"{palette['zh']}{meta['zh']}"
            en[f"item.steelcloud.{name}"] = f"{palette['en']} {meta['en']}"

    for path, extra in ((LANG_DIR / "zh_cn.json", zh), (LANG_DIR / "en_us.json", en)):
        data = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {}
        data.update(extra)
        path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    print(f"generated {len(PALETTES) * len(KINDS)} tools: png + model + recipe + lang")


if __name__ == "__main__":
    main()
