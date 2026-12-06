#!/usr/bin/env python3
"""生成「随机附魔书」16×16 物品贴图。

以原版附魔书贴图为骨架（形状、书脊、飘带都沿用原版），按亮度重映射成深紫色系，
再在封面中央叠一个金色问号，和原版蓝书区分开。

用法：
    python3 tools/gen_random_enchant_book.py [--jar <minecraft jar>] [--preview]
默认从 Loom 缓存里的合并客户端 jar 取素材。
"""
from __future__ import annotations

import argparse
import glob
import io
import os
import zipfile

from PIL import Image

RAMP = ["#1B1029", "#2C1A40", "#42285C", "#5B3A79", "#7A5298", "#9E75B9", "#C6A6DB"]
GOLD = (224, 178, 69, 255)
GOLD_DARK = (150, 110, 32, 255)
QUESTION = [
    ".###.",
    "#...#",
    "....#",
    "...#.",
    "..#..",
    ".....",
    "..#..",
]


def hexc(h):
    h = h.lstrip("#")
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def lerp(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3))


def ramp_color(t):
    cols = [hexc(c) for c in RAMP]
    t = max(0.0, min(1.0, t))
    x = t * (len(cols) - 1)
    i = int(x)
    if i >= len(cols) - 1:
        return cols[-1]
    return lerp(cols[i], cols[i + 1], x - i)


def default_jar():
    hits = glob.glob("/home/user/.gradle/caches/fabric-loom/minecraftMaven/net/minecraft/"
                     "minecraft-merged/*/minecraft-merged-*.jar")
    hits = [h for h in hits if "intermediary" not in h]
    if not hits:
        raise SystemExit("找不到 Minecraft jar，请用 --jar 指定")
    return sorted(hits)[-1]


def build(jar: str) -> Image.Image:
    with zipfile.ZipFile(jar) as z:
        raw = z.read("assets/minecraft/textures/item/enchanted_book.png")
    src = Image.open(io.BytesIO(raw)).convert("RGBA")
    if src.size != (16, 16):
        src = src.resize((16, 16), Image.NEAREST)
    out = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = src.load()
    dst = out.load()
    for y in range(16):
        for x in range(16):
            r, g, b, a = px[x, y]
            if a == 0:
                continue
            t = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
            # 原版书偏亮，压暗一点更像深紫皮革
            t = t * 0.88
            cr, cg, cb = ramp_color(t)
            dst[x, y] = (cr, cg, cb, a)

    # 金色问号：画在封面偏中位置，先画暗金描边再画亮金
    ox, oy = 5, 4
    for dy, row in enumerate(QUESTION):
        for dx, ch in enumerate(row):
            if ch == "#":
                x, y = ox + dx, oy + dy
                if dst[x, y][3] != 0:
                    dst[x, y] = GOLD
    # 右下角一块小金扣，强调“随机/等级”
    for x, y in [(11, 11), (12, 11), (11, 12)]:
        dst[x, y] = GOLD_DARK
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--jar", default=default_jar())
    ap.add_argument("--preview", action="store_true")
    args = ap.parse_args()

    img = build(args.jar)
    out = os.path.join("steelcloud-survival", "src", "main", "resources", "assets",
                       "steelcloud", "textures", "item", "random_enchant_book.png")
    os.makedirs(os.path.dirname(out), exist_ok=True)
    img.save(out)
    print("wrote", out)
    if args.preview:
        prev = img.resize((16 * 10, 16 * 10), Image.NEAREST)
        bg = Image.new("RGBA", prev.size, (24, 20, 30, 255))
        bg.alpha_composite(prev)
        p = "random_enchant_book_preview.png"
        bg.save(p)
        print("wrote", p)


if __name__ == "__main__":
    main()
