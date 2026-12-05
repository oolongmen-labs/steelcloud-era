#!/usr/bin/env python3
"""生成工业模块的方块贴图（蒸汽机核心 / 铜水管）。

风格与 tools/gen_item_textures.py 一致：16×16、有限调色板、确定性噪声，
不依赖原版模板，可随时重跑覆盖。

用法:
    python3 tools/gen_industry_textures.py
"""
from __future__ import annotations

import random
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
BLOCK_DIR = ROOT / "steelcloud-industry/src/main/resources/assets/steelcloud-industry/textures/block"
PREVIEW = ROOT.parent / "industry_textures_preview.png"

# 调色板：钢灰主体 + 铜件 + 仪表
STEEL_DARK = (58, 62, 68)
STEEL = (78, 83, 90)
STEEL_LIGHT = (104, 110, 118)
STEEL_HILITE = (132, 139, 148)
COPPER_DARK = (122, 74, 38)
COPPER = (176, 106, 51)
COPPER_LIGHT = (208, 141, 78)
BRASS = (226, 178, 92)
GAUGE_FACE = (222, 214, 196)
NEEDLE = (176, 52, 44)
RIVET = (146, 152, 160)


def noise(base, seed, amount=6):
    rng = random.Random(seed)
    c = list(base)
    for i in range(3):
        c[i] = max(0, min(255, c[i] + rng.randint(-amount, amount)))
    return tuple(c)


def steam_engine_core() -> Image.Image:
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    # 钢板底：4 块拼接，边界略暗
    for y in range(16):
        for x in range(16):
            base = STEEL if (x // 8 + y // 8) % 2 == 0 else STEEL_DARK
            px[x, y] = noise(base, (x * 31 + y * 17), 5) + (255,)
    # 板缝
    for i in range(16):
        px[7, i] = (46, 50, 56, 255)
        px[8, i] = (52, 56, 62, 255)
        px[i, 7] = (46, 50, 56, 255)
        px[i, 8] = (52, 56, 62, 255)
    # 四角铆钉
    for (cx, cy) in ((1, 1), (14, 1), (1, 14), (14, 14), (4, 4), (11, 4), (4, 11), (11, 11)):
        px[cx, cy] = RIVET + (255,)
        px[cx, min(15, cy + 1)] = (96, 101, 108, 255)

    # 中部铜制锅炉带（y=10..12）
    for x in range(2, 14):
        px[x, 10] = COPPER_LIGHT + (255,)
        px[x, 11] = COPPER + (255,)
        px[x, 12] = COPPER_DARK + (255,)
    for x in (2, 13):
        for y in range(10, 13):
            px[x, y] = (96, 58, 30, 255)
    # 铜带高光
    for x in range(3, 13):
        if x % 3 == 0:
            px[x, 10] = BRASS + (255,)

    # 右上仪表：黄铜圈 + 米白表盘 + 红针
    for y in range(2, 7):
        for x in range(10, 15):
            dx, dy = x - 12, y - 4
            if dx * dx + dy * dy <= 5:
                px[x, y] = BRASS + (255,)
    for y in range(3, 6):
        for x in range(11, 14):
            px[x, y] = GAUGE_FACE + (255,)
    px[12, 3] = NEEDLE + (255,)
    px[13, 4] = NEEDLE + (255,)
    px[12, 4] = (120, 96, 60, 255)

    # 左下排气小口
    for x in range(2, 6):
        px[x, 3] = (40, 44, 49, 255)
        px[x, 4] = (66, 70, 77, 255)
    px[2, 3] = STEEL_HILITE + (255,)
    return img


def copper_pipe() -> Image.Image:
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    # 竖纹铜管：中间 8 像素宽为管身，两侧加深表示圆管
    for y in range(16):
        for x in range(4, 12):
            px[x, y] = noise(COPPER, x * 13 + y * 7, 5) + (255,)
        px[4, y] = COPPER_DARK + (255,)
        px[5, y] = (152, 90, 43, 255)
        px[10, y] = COPPER_LIGHT + (255,)
        px[11, y] = (110, 66, 34, 255)
    # 环形箍
    for ridge in (2, 8, 13):
        for x in range(3, 13):
            px[x, ridge] = BRASS + (255,)
        for x in range(3, 13):
            px[x, ridge + 1] = COPPER_DARK + (255,)
    # 竖向高光
    for y in range(16):
        if y % 4 == 0:
            px[7, y] = BRASS + (255,)
    return img


def drive_shaft() -> Image.Image:
    """钢制传动轴：管身钢灰，两端/中间套铜箍。"""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    for y in range(16):
        for x in range(4, 12):
            px[x, y] = noise(STEEL, x * 11 + y * 3, 5) + (255,)
        px[4, y] = STEEL_DARK + (255,)
        px[5, y] = STEEL_LIGHT + (255,)
        px[10, y] = STEEL_HILITE + (255,)
        px[11, y] = STEEL_DARK + (255,)
    # 铜箍
    for collar in (1, 7, 12):
        for x in range(3, 13):
            px[x, collar] = COPPER_LIGHT + (255,)
            px[x, collar + 1] = COPPER_DARK + (255,)
    # 管身高光点
    for y in range(16):
        if y % 5 == 2:
            px[7, y] = STEEL_HILITE + (255,)
    return img


def flywheel() -> Image.Image:
    """飞轮：外圈钢环 + 六根辐条 + 中心轮毂，底色深灰。"""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    for y in range(16):
        for x in range(16):
            px[x, y] = noise((46, 49, 55), x * 7 + y * 19, 4) + (255,)
    cx = cy = 7.5
    for y in range(16):
        for x in range(16):
            d = ((x - cx) ** 2 + (y - cy) ** 2) ** 0.5
            if 5.6 <= d <= 7.4:
                px[x, y] = noise(STEEL_LIGHT if d < 6.5 else STEEL, x * 5 + y * 23, 4) + (255,)
            elif 1.6 <= d <= 2.6:
                px[x, y] = STEEL_HILITE + (255,)
    # 辐条（六向）
    spoke_pairs = [(0, 1), (1, 0), (1, 1), (1, -1), (-1, 1), (0, -1)]
    for (dx, dy) in spoke_pairs:
        for t in range(2, 7):
            x, y = int(round(cx + dx * t)), int(round(cy + dy * t))
            if 0 <= x < 16 and 0 <= y < 16:
                px[x, y] = STEEL + (255,)
    # 轮毂
    px[7, 7] = BRASS + (255,)
    px[8, 8] = BRASS + (255,)
    px[7, 8] = COPPER_DARK + (255,)
    px[8, 7] = COPPER_DARK + (255,)
    return img


def mechanical_coupling() -> Image.Image:
    """机械联轴器：钢法兰 + 四角铜螺栓 + 中心轴毂 + 两侧铜带（Create 侧的橘色点缀）。"""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    # 法兰面：中间亮、边缘暗，制造轻微凸起感
    for y in range(16):
        for x in range(16):
            edge = min(x, y, 15 - x, 15 - y)
            base = STEEL_HILITE if edge >= 4 else (STEEL if edge >= 2 else STEEL_DARK)
            px[x, y] = noise(base, (x * 37 + y * 19), 4) + (255,)
    # 外框倒角
    for i in range(16):
        px[i, 0] = (44, 47, 52, 255)
        px[0, i] = (44, 47, 52, 255)
        px[i, 15] = (96, 102, 110, 255)
        px[15, i] = (96, 102, 110, 255)
    # 四角铜螺栓
    for (cx, cy) in ((2, 2), (13, 2), (2, 13), (13, 13)):
        px[cx, cy] = BRASS + (255,)
        px[cx + (1 if cx < 8 else -1), cy] = COPPER + (255,)
        px[cx, cy + (1 if cy < 8 else -1)] = COPPER_DARK + (255,)
    # 左右铜带（对接两端轴的散热/密封圈）
    for y in range(4, 12):
        px[0, y] = COPPER_DARK + (255,)
        px[1, y] = COPPER + (255,)
        px[14, y] = COPPER + (255,)
        px[15, y] = COPPER_DARK + (255,)
    # 中心轴毂：黄铜环 + 深色轴孔
    for y in range(5, 11):
        for x in range(5, 11):
            dx, dy = x - 7.5, y - 7.5
            d2 = dx * dx + dy * dy
            if d2 <= 2.0:
                px[x, y] = (52, 56, 62, 255)
            elif d2 <= 9.5:
                px[x, y] = BRASS + (255,)
    # 轴毂高光与阴影，避免死板
    px[6, 6] = COPPER_LIGHT + (255,)
    px[9, 9] = COPPER_DARK + (255,)
    return img



def hydraulic_press() -> Image.Image:
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    # 钢板底
    for y in range(16):
        for x in range(16):
            base = STEEL if (x // 8 + y // 8) % 2 == 0 else STEEL_DARK
            px[x, y] = noise(base, (x * 41 + y * 23), 5) + (255,)
    # 板缝（十字）
    for i in range(16):
        px[7, i] = (46, 50, 56, 255)
        px[i, 7] = (46, 50, 56, 255)
    # 中央液压柱：竖直铜柱 + 高光，两侧深槽
    for y in range(2, 14):
        px[6, y] = (40, 44, 50, 255)
        px[9, y] = (40, 44, 50, 255)
        px[7, y] = COPPER if y % 4 else COPPER_LIGHT
        px[8, y] = COPPER_DARK
    # 柱顶/柱底压头
    for x in range(5, 11):
        px[x, 2] = BRASS + (255,)
        px[x, 13] = BRASS + (255,)
    # 四角螺栓
    for (cx, cy) in ((1, 1), (14, 1), (1, 14), (14, 14)):
        px[cx, cy] = RIVET + (255,)
    return img


def detector() -> Image.Image:
    """检测仪：铜壳手持仪表，正面深色表盘 + 亮针。"""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    # 手柄
    for y in range(9, 15):
        for x in range(6, 10):
            px[x, y] = noise(STEEL_DARK if x in (6, 9) else STEEL, x * 13 + y * 7, 4) + (255,)
    # 表壳
    for y in range(1, 10):
        for x in range(3, 13):
            edge = x in (3, 12) or y in (1, 9)
            px[x, y] = (COPPER_DARK if edge else COPPER) + (255,)
    # 表盘
    for y in range(3, 8):
        for x in range(5, 11):
            px[x, y] = GAUGE_FACE + (255,)
    # 指针
    px[7, 5] = NEEDLE + (255,)
    px[8, 4] = NEEDLE + (255,)
    px[8, 5] = NEEDLE + (255,)
    # 四角黄铜螺栓
    for (cx, cy) in ((4, 2), (11, 2), (4, 8), (11, 8)):
        px[cx, cy] = BRASS + (255,)
    return img


def main() -> None:
    BLOCK_DIR.mkdir(parents=True, exist_ok=True)
    textures = {
        "steam_engine_core": steam_engine_core(),
        "copper_water_pipe": copper_pipe(),
        "drive_shaft": drive_shaft(),
        "flywheel": flywheel(),
        "mechanical_coupling": mechanical_coupling(),
        "hydraulic_press": hydraulic_press(),
    }
    for name, image in textures.items():
        image.save(BLOCK_DIR / f"{name}.png")

    item_dir = ROOT / "steelcloud-industry/src/main/resources/assets/steelcloud-industry/textures/item"
    item_dir.mkdir(parents=True, exist_ok=True)
    detector().save(item_dir / "detector.png")

    # 预览：8 倍放大 + 深色底
    scale = 8
    pad = 12
    width = pad + len(textures) * (16 * scale + pad)
    preview = Image.new("RGBA", (width, 16 * scale + 2 * pad), (30, 32, 36, 255))
    for index, image in enumerate(textures.values()):
        big = image.resize((16 * scale, 16 * scale), Image.NEAREST)
        preview.alpha_composite(big, (pad + index * (16 * scale + pad), pad))
    preview.save(PREVIEW)
    print(f"wrote {len(textures)} textures -> {BLOCK_DIR}")
    print(f"preview -> {PREVIEW}")


if __name__ == "__main__":
    main()
