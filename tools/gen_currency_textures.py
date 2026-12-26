#!/usr/bin/env python3
"""生成钢云币（6 档面额）、钱包、营业执照的 16×16 贴图。

风格对齐原版物品图：
- 1px 深色描边保证剪影可读，光源固定左上，四阶色（高光 / 基色 / 暗部 / 描边）；
- 每张图颜色数控制在 6~9 种，不做整块对角渐变（那会糊成「皮球」）；
- 面额靠「币环颜色」区分，不再靠亮度叠暗；金面彩环是钢云币的既定外观，六档排开是一条色阶。

用法：python3 tools/gen_currency_textures.py
加 --with-wallet-license 时顺带重画钱包与营业执照（这两张目前有手工微调，默认不覆盖）。
"""
import math
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
COIN_DIR = ROOT / "steelcloud-core/src/main/resources/assets/steelcloud/textures/item"
CORE_ITEM_DIR = ROOT / "steelcloud-core/src/main/resources/assets/steelcloud/textures/item"
SOC_DIR = ROOT / "steelcloud-society/src/main/resources/assets/steelcloud-society/textures/item"

COIN_PREFIX = "coin"

# 金：基色 / 高光 / 暗部 / 描边
GOLD = (0xE6, 0xB9, 0x45, 0)
GOLD_L = (0xFD, 0xF2, 0xAC)
GOLD_D = (0xA0, 0x74, 0x19)
GOLD_K = (0x5E, 0x3F, 0x0B)

# 环色阶梯：面额 1 → 100，青 → 草绿 → 黄绿 → 橙 → 红 → 紫
RINGS = {
    1: ((0x3E, 0xA9, 0xBF), (0x8C, 0xDD, 0xEE), (0x1C, 0x5A, 0x6A), (0x0C, 0x30, 0x3A)),
    5: ((0x4C, 0xB0, 0x62), (0x94, 0xE0, 0xA6), (0x22, 0x60, 0x30), (0x10, 0x36, 0x1A)),
    10: ((0xC0, 0xCC, 0x39), (0xE6, 0xF0, 0x92), (0x77, 0x81, 0x1C), (0x42, 0x49, 0x0D)),
    20: ((0xD5, 0x86, 0x34), (0xF8, 0xC2, 0x84), (0x76, 0x42, 0x11), (0x42, 0x23, 0x07)),
    50: ((0xC6, 0x4C, 0x43), (0xF0, 0x94, 0x87), (0x6C, 0x1F, 0x1A), (0x3D, 0x0F, 0x0A)),
    100: ((0x8C, 0x54, 0xBE), (0xC8, 0x99, 0xE9), (0x4A, 0x26, 0x71), (0x27, 0x13, 0x40)),
}


def coin(ring):
    """金面彩环币：外描边 → 金边 → 压线 → 彩环 → 金芯。钢云币沿用这套外观。"""
    base, light, dark, deep = ring
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    p = img.load()
    kind = {}
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5)
            if d > 6.2:
                continue
            if d > 5.75:
                c, t = GOLD_K, "K"
            elif d > 5.05:
                c, t = GOLD[:3], "G"
            elif d > 4.60:
                c, t = GOLD_D, "S"
            elif d > 3.10:
                c, t = base, "R"
            else:
                c, t = GOLD[:3], "C"
            p[x, y] = c + (255,)
            kind[(x, y)] = t

    # 金边上左受光、下右落影
    for xy in [(5, 3), (4, 4), (3, 5), (3, 6)]:
        if kind.get(xy) == "G":
            p[xy] = GOLD_L + (255,)
    for xy in [(12, 11), (11, 12), (12, 12), (12, 13), (13, 9), (10, 13)]:
        if kind.get(xy) == "G":
            p[xy] = GOLD_D + (255,)
    # 彩环：同样只点上左亮 / 下右暗，保持环连续
    for xy in [(4, 5), (5, 4), (3, 6), (4, 4)]:
        if kind.get(xy) == "R":
            p[xy] = light + (255,)
    for xy in [(11, 11), (10, 12), (12, 10), (11, 10)]:
        if kind.get(xy) == "R":
            p[xy] = dark + (255,)
    # 金芯亮暗
    for xy in [(6, 5), (5, 6), (6, 6)]:
        if kind.get(xy) == "C":
            p[xy] = GOLD_L + (255,)
    for xy in [(9, 9), (10, 9), (9, 10)]:
        if kind.get(xy) == "C":
            p[xy] = GOLD_D + (255,)
    # 中心刻记：菱形小星，一个纯白高光点
    for xy in [(7, 6), (8, 6), (7, 7), (8, 7)]:
        p[xy] = GOLD_D + (255,)
    p[7, 6] = GOLD_L + (255,)
    p[8, 6] = GOLD_L + (255,)
    p[7, 7] = (0xFF, 0xFD, 0xEF, 255)
    return img


def wallet():
    """合起来的皮夹：两张钞票探出、折缝、金搭扣。"""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    p = img.load()
    K = (0x2B, 0x18, 0x0A)
    L = (0xDA, 0xA2, 0x6A)
    B = (0xAC, 0x74, 0x43)
    D = (0x7E, 0x50, 0x2A)
    DD = (0x55, 0x33, 0x19)
    G = (0xC9, 0x9B, 0x33)
    GL = (0xF6, 0xE2, 0x9A)
    GD = (0x86, 0x63, 0x18)
    CY = (0x7A, 0xD3, 0xE2)
    YE = (0xF7, 0xE8, 0x9C)

    # 探出的两张钞票（各自带描边，错位 1px）
    for x in range(6, 11):
        p[x, 1] = YE + (255,)
    p[5, 1] = K + (255,)
    p[11, 1] = K + (255,)
    for x in range(5, 10):
        p[x, 2] = CY + (255,)

    # 主体 x2..13 / y3..14，圆角
    for y in range(3, 15):
        for x in range(2, 14):
            if (x, y) in [(2, 3), (13, 3), (2, 14), (13, 14)]:
                continue
            if x in (2, 13) or y in (3, 14):
                p[x, y] = K + (255,)
            elif (x, y) in [(2, 4), (2, 5), (3, 3)]:
                p[x, y] = L + (255,)
            elif (x, y) in [(13, 13), (12, 14), (13, 12)]:
                p[x, y] = K + (255,)
            elif y == 4 or x == 3:
                p[x, y] = L + (255,)
            elif y == 9:
                p[x, y] = DD + (255,)
            elif y >= 12 or x >= 12:
                p[x, y] = D + (255,)
            else:
                p[x, y] = B + (255,)
    for x in range(3, 13):
        p[x, 8] = D + (255,)
    # 金搭扣压在折缝上
    for xy in [(7, 9), (8, 9), (7, 10), (8, 10)]:
        p[xy] = G + (255,)
    p[7, 9] = GL + (255,)
    p[8, 10] = GD + (255,)
    return img


def license():
    """营业执照：米色证书纸、金色上框、折角、三行墨字、右下红章。"""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    p = img.load()
    K = (0x4E, 0x43, 0x2F)
    CR = (0xF9, 0xF5, 0xE8)
    CD = (0xE2, 0xD8, 0xBD)
    DD = (0xC0, 0xB3, 0x93)
    INK = (0x8A, 0x7D, 0x60)
    GOLD_SEAL = (0xC9, 0x9B, 0x33)
    GDL = (0xEF, 0xD9, 0x94)
    RED = (0xAE, 0x30, 0x25)
    REDL = (0xDA, 0x70, 0x60)

    for y in range(1, 15):
        for x in range(2, 14):
            if (x, y) in [(12, 1), (13, 1), (13, 2)]:
                continue
            if x in (2, 13) or y in (1, 14):
                p[x, y] = K + (255,)
            elif x == 12 and y <= 2:
                p[x, y] = K + (255,)
            elif y == 2 or x == 3:
                p[x, y] = (0xFF, 0xFC, 0xF4, 255)
            elif y >= 13:
                p[x, y] = CD + (255,)
            else:
                p[x, y] = CR + (255,)
    # 右上折角露出纸背
    for xy in [(12, 2), (12, 3), (13, 2), (13, 3)]:
        p[xy] = DD + (255,)
    for x in range(4, 12):
        p[x, 4] = GDL + (255,)
    for x in range(5, 10):
        p[x, 6] = (0x5A, 0x50, 0x3F, 255)
    for x in range(5, 9):
        p[x, 8] = INK + (255,)
    for x in range(5, 11):
        p[x, 10] = INK + (255,)
    for xy in [(9, 11), (10, 11), (11, 11), (9, 12), (10, 12), (11, 12), (9, 13), (10, 13)]:
        p[xy] = RED + (255,)
    p[9, 11] = REDL + (255,)
    p[10, 12] = GOLD_SEAL + (255,)
    return img


def main():
    COIN_DIR.mkdir(parents=True, exist_ok=True)
    for denom, ring in RINGS.items():
        coin(ring).save(COIN_DIR / f"{COIN_PREFIX}_{denom}.png")
    # 无 CustomModelData 的兜底：与面额 1 同外观
    coin(RINGS[1]).save(COIN_DIR / f"{COIN_PREFIX}.png")
    if "--with-wallet-license" in sys.argv[1:]:
        CORE_ITEM_DIR.mkdir(parents=True, exist_ok=True)
        wallet().save(CORE_ITEM_DIR / "wallet.png")
        SOC_DIR.mkdir(parents=True, exist_ok=True)
        license().save(SOC_DIR / "business_license.png")
    print("textures written")


if __name__ == "__main__":
    main()
