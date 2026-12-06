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

# 三档各一套色阶：一阶深紫、二阶青碧、三阶金橙；问号颜色与封面色形成对比。
STYLES = {
    1: {
        "ramp": ["#1B1029", "#2C1A40", "#42285C", "#5B3A79", "#7A5298", "#9E75B9", "#C6A6DB"],
        "mark": (224, 178, 69, 255),
        "mark_dark": (150, 110, 32, 255),
        "outline": None,
    },
    2: {
        "ramp": ["#06201D", "#0D3530", "#155047", "#1F6E60", "#2E9080", "#4FB3A1", "#8FD8C9"],
        "mark": (198, 244, 232, 255),
        "mark_dark": (56, 122, 110, 255),
        "outline": None,
    },
    3: {
        "ramp": ["#2A1B05", "#4A3007", "#6E4809", "#96670F", "#C08A18", "#E3B23C", "#F7DA8A"],
        # 金色封面上的深色问号对比不足，改成暖白字 + 深棕描边
        "mark": (255, 247, 226, 255),
        "mark_dark": (58, 18, 12, 255),
        "outline": (52, 16, 8, 255),
    },
}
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


def ramp_color(t, ramp):
    cols = [hexc(c) for c in ramp]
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


def build(jar: str, tier: int = 1) -> Image.Image:
    style = STYLES[tier]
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
            cr, cg, cb = ramp_color(t, style["ramp"])
            dst[x, y] = (cr, cg, cb, a)

    # 问号：画在封面偏中位置；需要描边的档位先扩一圈深色再盖本体
    ox, oy = 5, 4
    glyph = [(ox + dx, oy + dy)
             for dy, row in enumerate(QUESTION)
             for dx, ch in enumerate(row) if ch == "#"]
    if style["outline"] is not None:
        for x, y in glyph:
            for dx in (-1, 0, 1):
                for dy in (-1, 0, 1):
                    nx, ny = x + dx, y + dy
                    if not (0 <= nx < 16 and 0 <= ny < 16):
                        continue
                    if (nx, ny) in glyph:
                        continue
                    if dst[nx, ny][3] != 0:
                        dst[nx, ny] = style["outline"]
    for x, y in glyph:
        if dst[x, y][3] != 0:
            dst[x, y] = style["mark"]
    # 右下角一块小金扣，强调“随机/等级”
    for x, y in [(11, 11), (12, 11), (11, 12)]:
        dst[x, y] = style["mark_dark"]
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--jar", default=default_jar())
    ap.add_argument("--preview", action="store_true")
    args = ap.parse_args()

    tex_dir = os.path.join("steelcloud-survival", "src", "main", "resources", "assets",
                           "steelcloud", "textures", "item")
    os.makedirs(tex_dir, exist_ok=True)
    images = {}
    for tier, name in ((1, "random_enchant_book.png"),
                       (2, "random_enchant_book_t2.png"),
                       (3, "random_enchant_book_t3.png")):
        img = build(args.jar, tier)
        images[tier] = img
        out = os.path.join(tex_dir, name)
        img.save(out)
        print("wrote", out)
    if args.preview:
        gap = 8
        cell = 16 * 10
        width = cell * 3 + gap * 4
        bg = Image.new("RGBA", (width, cell + gap * 2), (24, 20, 30, 255))
        for i, tier in enumerate((1, 2, 3)):
            prev = images[tier].resize((cell, cell), Image.NEAREST)
            bg.alpha_composite(prev, (gap + i * (cell + gap), gap))
        p = "random_enchant_book_preview.png"
        bg.save(p)
        print("wrote", p)


if __name__ == "__main__":
    main()
