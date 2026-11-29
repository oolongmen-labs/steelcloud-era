#!/usr/bin/env python3
"""生成钢云纪元材料的占位贴图（16×16）。

正式美术资源到位后删除本脚本即可；仓库里的 PNG 保持原样提交。
用法：python3 tools/gen_placeholder_textures.py
"""
import random
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]

CORE_ITEMS = {
    "steel_ingot": ((150, 158, 168), (86, 94, 104), (205, 212, 222), "ingot"),
    "steel_plate": ((164, 172, 182), (96, 104, 114), (219, 225, 233), "plate"),
    "steel_bearing": ((138, 146, 156), (78, 86, 96), (200, 208, 218), "ring"),
    "copper_plate": ((196, 122, 78), (122, 72, 42), (232, 158, 112), "plate"),
    "iron_plate": ((196, 200, 204), (124, 128, 132), (232, 236, 240), "plate"),
    "hardened_copper_mesh": ((150, 92, 58), (88, 52, 32), (188, 124, 84), "mesh"),
    "scorched_steel_ingot": ((92, 86, 84), (44, 40, 40), (168, 120, 78), "ingot"),
    "scorched_steel_plate": ((104, 96, 92), (48, 44, 44), (180, 130, 84), "plate"),
}
CORE_BLOCKS = {
    "scorched_steel_block": ((96, 90, 88), (42, 38, 38), (86, 84, 82)),
}
SURVIVAL_ITEMS = {
    "bamboo_fiber": ((186, 204, 138), (110, 132, 78), (216, 228, 176), "fiber"),
    "bamboo_alloy_ingot": ((168, 178, 120), (102, 112, 68), (208, 216, 164), "ingot"),
}
SURVIVAL_BLOCKS = {
    "bamboo_alloy_block": ((164, 176, 118), (98, 110, 64), (200, 210, 152)),
}


def draw(base, dark, light, name, kind):
    random.seed(name)
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    if kind == "ingot":
        for y in range(4, 13):
            for x in range(2, 14):
                t = (y - 4) / 8
                img.putpixel((x, y), tuple(int(base[i] * (0.85 + 0.25 * (1 - t))) for i in range(3)) + (255,))
        d.rectangle([2, 4, 13, 12], outline=dark + (255,))
        d.line([3, 5, 12, 5], fill=light + (255,))
        d.line([4, 11, 11, 11], fill=dark + (255,))
    elif kind == "plate":
        d.rectangle([1, 3, 14, 12], fill=base + (255,), outline=dark + (255,))
        d.line([2, 4, 13, 4], fill=light + (255,))
        d.line([2, 11, 13, 11], fill=dark + (255,))
    elif kind == "ring":
        d.ellipse([1, 1, 14, 14], fill=base + (255,), outline=dark + (255,))
        d.ellipse([5, 5, 10, 10], fill=(0, 0, 0, 0), outline=dark + (255,))
    elif kind == "mesh":
        d.rectangle([1, 2, 14, 13], fill=base + (255,), outline=dark + (255,))
        for x in range(3, 14, 2):
            d.line([x, 3, x, 12], fill=dark + (255,))
        for y in range(4, 12, 2):
            d.line([2, y, 13, y], fill=dark + (255,))
    elif kind == "fiber":
        for i, x in enumerate(range(1, 15, 2)):
            d.line([x, 2, x + 1, 13], fill=(base if i % 2 == 0 else light) + (255,))
    elif kind == "block":
        for y in range(16):
            for x in range(16):
                shade = random.randint(-14, 14)
                img.putpixel((x, y), tuple(max(0, min(255, base[i] + shade)) for i in range(3)) + (255,))
        for g in (0, 15):
            d.line([0, g, 15, g], fill=dark + (255,))
            d.line([g, 0, g, 15], fill=dark + (255,))
    return img


def save(module, kind_dir, name, img):
    out = ROOT / module / "src/main/resources/assets/steelcloud/textures" / kind_dir / f"{name}.png"
    out.parent.mkdir(parents=True, exist_ok=True)
    img.save(out, "PNG")
    print("wrote", out.relative_to(ROOT))


def main():
    for name, (b, dk, lt, kind) in CORE_ITEMS.items():
        save("steelcloud-core", "item", name, draw(b, dk, lt, name, kind))
    for name, (b, dk, lt) in CORE_BLOCKS.items():
        save("steelcloud-core", "block", name, draw(b, dk, lt, name, "block"))
    for name, (b, dk, lt, kind) in SURVIVAL_ITEMS.items():
        save("steelcloud-survival", "item", name, draw(b, dk, lt, name, kind))
    for name, (b, dk, lt) in SURVIVAL_BLOCKS.items():
        save("steelcloud-survival", "block", name, draw(b, dk, lt, name, "block"))


if __name__ == "__main__":
    main()
