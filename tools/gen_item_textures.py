#!/usr/bin/env python3
"""按原版风格生成物品 / 盔甲贴图。

思路：不自己画形状，而是取原版贴图当骨架（锭、盔甲、纸、绳、袋子……），
把像素按亮度重映射到本模组的材质色阶。这样形状、描边、明暗结构都是原版的，
只换配色，因此 16×16 下不会有"程序生成感"。

用法：
    # 1) 从原版客户端 jar 里取出模板（只需一次）
    unzip -o -q <minecraft-client>.jar \
      'assets/minecraft/textures/item/*.png' \
      'assets/minecraft/textures/models/armor/*.png' -d /tmp/vanilla
    # 2) 生成
    python3 tools/gen_item_textures.py --vanilla /tmp/vanilla/assets/minecraft/textures

只覆盖 steelcloud 命名空间下的物品/盔甲贴图与盔甲层贴图；
方块贴图见 tools/gen_block_textures.py，货币面额贴图见 tools/gen_currency_textures.py。
"""
from __future__ import annotations

import argparse
import os
from PIL import Image

# ---------------------------------------------------------------- 材质色阶
# 顺序：最暗 -> 最亮。都从对应方块/锭的既有配色里取，保证方块与物品同色系。
RAMPS = {
    "steel":        ["#333A42", "#4C545E", "#6E7783", "#98A2AE", "#C4CDD9", "#E7EEF6"],
    "scorched":     ["#131010", "#241E1C", "#3A312E", "#575049", "#7A6E62", "#9C8E7E"],
    "aluminum":     ["#4E545C", "#6B727B", "#8A929C", "#AAB2BD", "#CCD3DC", "#EFF4FA"],
    "aluminum_al":  ["#4A505A", "#666D78", "#868E9B", "#A6AEBC", "#C6CFDE", "#E7EFF8"],
    "bamboo_al":    ["#3E4A18", "#55662A", "#71852F", "#8FA545", "#B2C766", "#D2E092"],
    "bamboo_fiber": ["#2F3A12", "#45531F", "#5E7029", "#7A8F36", "#9CB24C", "#C0D26C"],
    "copper":       ["#5A2E17", "#7E3F1F", "#A85729", "#C9743A", "#E09A5F", "#F3C08C"],
    "iron":         ["#4A4A4E", "#6E6E72", "#909094", "#B4B4B8", "#D6D6DA", "#F0F0F4"],
    "quartz":       ["#8A8692", "#ADA7B4", "#CFC9D6", "#E8E4EE", "#F8F6FB", "#FFFFFF"],
    "glorynight":   ["#2B2340", "#453B63", "#6A5C92", "#9486BF", "#C4B9E2", "#F2ECFF"],
    "suit_fabric":  ["#3A2E22", "#56452F", "#7A6440", "#A08A62", "#C4B084", "#E0D3AE"],
    "leather":      ["#2E1A0E", "#4A2A18", "#6E3F22", "#8F562F", "#B27445", "#D19A67"],
}


def hexc(h):
    if not isinstance(h, str):
        return tuple(h[:3])
    h = h.lstrip("#")
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def lum(px) -> float:
    return 0.299 * px[0] + 0.587 * px[1] + 0.114 * px[2]


def ramp_lookup(colors, t: float):
    colors = [hexc(c) for c in colors]
    t = max(0.0, min(1.0, t))
    if t >= 1.0:
        return colors[-1]
    x = t * (len(colors) - 1)
    i = int(x)
    f = x - i
    a, b = colors[i], colors[min(i + 1, len(colors) - 1)]
    return tuple(round(a[k] + (b[k] - a[k]) * f) for k in range(3))


def remap(img: Image.Image, ramp, lo: float = 0.02, hi: float = 0.98) -> Image.Image:
    """按亮度分位把不透明像素映射到 ramp，保留原有明暗层次。"""
    img = img.convert("RGBA")
    px = img.load()
    w, h = img.size
    pts = [(x, y) for y in range(h) for x in range(w) if px[x, y][3] > 8]
    if not pts:
        return img
    ls = sorted(lum(px[x, y]) for x, y in pts)
    a = ls[int(len(ls) * lo)]
    b = ls[int(len(ls) * hi)]
    if b <= a:
        b = a + 1
    out = img.copy()
    op = out.load()
    for x, y in pts:
        t = (lum(px[x, y]) - a) / (b - a)
        r, g, bl = ramp_lookup(ramp, t)
        op[x, y] = (r, g, bl, px[x, y][3])
    return out


# ------------------------------------------------------- 手绘（原版里没有的形状）
def bearing(ramp) -> Image.Image:
    """钢制轴承：圆环（内外倒角 + 左上来光），中间留轴孔。"""
    cols = [hexc(c) for c in ramp]
    out = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = out.load()
    cx = cy = 7.5
    for y in range(16):
        for x in range(16):
            d = ((x - cx) ** 2 + (y - cy) ** 2) ** 0.5
            if d < 2.5 or d > 6.0:
                continue
            t = 0.66 - 0.30 * ((x - cx) + (y - cy)) / 9.5
            if d < 3.2:                       # 内圈倒角：压暗
                t -= 0.30
            elif d > 5.0 and (x + y) < 16:    # 外圈受光
                t += 0.26
            px[x, y] = ramp_lookup(cols, t) + (255,)
    return out


def plate(ramp) -> Image.Image:
    """板材：带倒角的薄板 + 一道斜向反光（原版没有对应形状，按金属块的受光逻辑手绘）。"""
    cols = [hexc(c) for c in ramp]
    out = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = out.load()
    x0, x1, y0, y1 = 2, 13, 4, 10
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            t = 0.80 - 0.34 * ((y - y0) / (y1 - y0)) - 0.10 * ((x - x0) / (x1 - x0))
            px[x, y] = ramp_lookup(cols, t) + (255,)
    # 斜向反光带
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            if (x - x0) - (y - y0) in (2, 3):
                px[x, y] = ramp_lookup(cols, 0.98) + (255,)
    # 倒角
    for x in range(x0, x1 + 1):
        px[x, y0] = ramp_lookup(cols, 0.92) + (255,)
        px[x, y1] = ramp_lookup(cols, 0.08) + (255,)
    for y in range(y0, y1 + 1):
        px[x0, y] = ramp_lookup(cols, 0.28) + (255,)
        px[x1, y] = ramp_lookup(cols, 0.16) + (255,)
    # 右下投影
    for x in range(x0 + 1, x1 + 1):
        px[x, y1 + 1] = (0, 0, 0, 64)
    for y in range(y0 + 1, y1 + 1):
        px[x1 + 1, y] = (0, 0, 0, 48)
    return out


def mesh(ramp) -> Image.Image:
    """硬铜网：12×12 的编织网片，深铜底 + 亮铜丝，四周留描边。"""
    cols = [hexc(c) for c in ramp]
    out = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = out.load()
    x0, x1, y0, y1 = 2, 13, 2, 13
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            a = (x - x0) % 3
            b = (y - y0) % 3
            if a == b == 0:
                px[x, y] = ramp_lookup(cols, 0.98) + (255,)   # 交叉点
            elif a == 0 or b == 0:
                px[x, y] = ramp_lookup(cols, 0.62) + (255,)   # 铜丝
            else:
                px[x, y] = ramp_lookup(cols, 0.20) + (255,)   # 网眼
    # 边框
    for x in range(x0, x1 + 1):
        px[x, y0 - 1] = ramp_lookup(cols, 0.05) + (255,)
        px[x, y1 + 1] = ramp_lookup(cols, 0.05) + (255,)
    for y in range(y0, y1 + 1):
        px[x0 - 1, y] = ramp_lookup(cols, 0.05) + (255,)
        px[x1 + 1, y] = ramp_lookup(cols, 0.05) + (255,)
    return out


def license() -> Image.Image:
    """营业执照：手绘的竖版文书 —— 米色纸面、装订边、四行字、右下角红章。"""
    cream = ["#8C7A58", "#B3A176", "#D6C79F", "#EDE3C7", "#FAF5E7"]
    ink = hexc("#6E6048")
    out = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = out.load()
    x0, x1, y0, y1 = 3, 12, 1, 14
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            t = 0.92 - 0.35 * ((y - y0) / (y1 - y0)) - 0.12 * ((x - x0) / (x1 - x0))
            px[x, y] = ramp_lookup(cream, t) + (255,)
    # 边框与装订边
    for x in range(x0, x1 + 1):
        px[x, y0] = ramp_lookup(cream, 0.35) + (255,)
        px[x, y1] = ramp_lookup(cream, 0.25) + (255,)
    for y in range(y0, y1 + 1):
        px[x1, y] = ramp_lookup(cream, 0.45) + (255,)
        px[x0, y] = ramp_lookup(cream, 0.18) + (255,)
    # 四行正文
    for i, y in enumerate((4, 6, 8, 11)):
        for x in range(x0 + 2, x1 - 2 if i < 3 else x1 - 5):
            px[x, y] = ink + (255,)
    # 右下角红章
    seal = ["#8E2B22", "#C94A3A", "#E8705C"]
    for y in range(10, 13):
        for x in range(9, 12):
            edge = x in (9, 11) or y in (10, 12)
            px[x, y] = hexc(seal[0] if edge else seal[1]) + (255,)
    px[10, 11] = hexc(seal[2]) + (255,)
    return out


def glorynight() -> Image.Image:
    """辉夜石：通透的深靛玉髓（垫形弧面），内部两层发光斑 —— 大范围柔光 + 偏下的小亮核。

    不使用任何原版轮廓：紫水晶碎片是细长棱柱、燧石是碎块，都会让人误认，
    所以这里按"宝石"逻辑手绘椭圆弧面，靠明暗与内发光表达材质。
    """
    body = ["#1A1445", "#241C58", "#30246E", "#3D2F86", "#4C3B9E", "#5D4AB4"]
    halo = (7.2, 8.6, 4.8, hexc("#7256DC"), 0.75)   # 第一层：大范围柔光
    core = (6.6, 10.0, 2.2, hexc("#EDE7FF"), 0.95)  # 第二层：偏下的亮核
    dark = hexc("#0B061E")
    rim_glow = hexc("#8E77DE")
    spec = hexc("#F5F0FF")

    def inside(x, y):
        return ((x - 7.5) / 5.6) ** 2 + ((y - 7.6) / 6.3) ** 2 <= 1.0

    out = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = out.load()
    for y in range(16):
        for x in range(16):
            if not inside(x, y):
                continue
            # 垫形弧面：越靠边越暗，左上来光
            d = (((x - 7.5) / 5.6) ** 2 + ((y - 7.6) / 6.3) ** 2) ** 0.5
            t = 0.62 - 0.28 * d ** 1.5 - 0.10 * (((x - 7.5) + (y - 7.6)) / 11.0)
            c = ramp_lookup(body, t)
            for (gx, gy, gr, gc, gs) in (halo, core):
                dd = ((x - gx) ** 2 + (y - gy) ** 2) ** 0.5
                if dd < gr:
                    c = tuple(round(c[k] * (1 - (1 - dd / gr) ** 1.4 * gs) + gc[k] * (1 - dd / gr) ** 1.4 * gs)
                              for k in range(3))
            px[x, y] = c + (255,)
    # 深色描边
    for y in range(16):
        for x in range(16):
            if px[x, y][3] == 0:
                continue
            if not all(inside(x + dx, y + dy) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                px[x, y] = tuple(round(px[x, y][k] * 0.45 + dark[k] * 0.55) for k in range(3)) + (255,)
    # 底边透光（玉髓是透的，光会从下沿漏出来）
    for (x, y) in [(6, 13), (7, 13), (8, 13), (9, 13), (5, 12), (10, 12), (4, 9)]:
        if inside(x, y):
            px[x, y] = tuple(round(px[x, y][k] * 0.60 + rim_glow[k] * 0.40) for k in range(3)) + (255,)
    # 左上高光
    for (x, y) in [(5, 3), (6, 3), (5, 4)]:
        if inside(x, y):
            px[x, y] = spec + (255,)
    return out


def wallet() -> Image.Image:
    """钱包：手绘对折皮夹 —— 皮面、缝线、金色搭扣。"""
    leather = [hexc(c) for c in RAMPS["leather"]]
    out = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = out.load()
    x0, x1, y0, y1 = 1, 14, 4, 13
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            t = 0.86 - 0.42 * ((y - y0) / (y1 - y0)) - 0.10 * ((x - x0) / (x1 - x0))
            px[x, y] = ramp_lookup(leather, t) + (255,)
    # 上盖边缘与折线
    for x in range(x0, x1 + 1):
        px[x, y0] = ramp_lookup(leather, 0.98) + (255,)
        px[x, y1] = ramp_lookup(leather, 0.10) + (255,)
        px[x, y0 + 3] = ramp_lookup(leather, 0.30) + (255,)
    for y in range(y0, y1 + 1):
        px[x0, y] = ramp_lookup(leather, 0.22) + (255,)
        px[x1, y] = ramp_lookup(leather, 0.15) + (255,)
    # 缝线
    for x in range(x0 + 2, x1 - 1, 2):
        px[x, y0 + 1] = ramp_lookup(leather, 0.99) + (255,)
        px[x, y1 - 1] = ramp_lookup(leather, 0.62) + (255,)
    # 金色搭扣
    gold, gold_d, gold_l = hexc("#A07419"), hexc("#5E3F0B"), hexc("#FDF2AC")
    for y in (10, 11):
        for x in (7, 8, 9):
            px[x, y] = gold + (255,)
    for x in (7, 8, 9):
        px[x, 9] = gold_d + (255,)
    px[7, 10] = gold_l + (255,)
    return out


# ---------------------------------------------------------------- 生成清单
def build(vanilla: str, out_core: str, out_survival: str, out_mc: str, out_society: str):
    V = lambda n: Image.open(os.path.join(vanilla, n))
    VA = lambda n: os.path.join(vanilla, "models", "armor", n)

    def save(img, path):
        os.makedirs(os.path.dirname(path), exist_ok=True)
        img.save(path)
        return path

    # ---- 锭 ----
    iron_ingot = V("item/iron_ingot.png")
    gold_ingot = V("item/gold_ingot.png")
    copper_ingot = V("item/copper_ingot.png")
    netherite_ingot = V("item/netherite_ingot.png")
    save(remap(iron_ingot, RAMPS["steel"]), f"{out_core}/steel_ingot.png")
    save(remap(netherite_ingot, RAMPS["scorched"]), f"{out_core}/scorched_steel_ingot.png")
    save(remap(iron_ingot, RAMPS["aluminum"]), f"{out_core}/aluminum_ingot.png")
    save(remap(gold_ingot, RAMPS["aluminum_al"]), f"{out_core}/aluminum_alloy_ingot.png")
    save(remap(copper_ingot, RAMPS["bamboo_al"]), f"{out_core}/bamboo_alloy_ingot.png")

    # ---- 板材：锭压扁 ----
    save(plate(RAMPS["steel"]), f"{out_core}/steel_plate.png")
    save(plate(RAMPS["scorched"]), f"{out_core}/scorched_steel_plate.png")
    save(plate(RAMPS["copper"]), f"{out_core}/copper_plate.png")
    save(plate(RAMPS["iron"]), f"{out_core}/iron_plate.png")

    # ---- 手绘零件 ----
    save(bearing(RAMPS["steel"]), f"{out_core}/steel_bearing.png")
    save(mesh(RAMPS["copper"]), f"{out_core}/hardened_copper_mesh.png")

    # ---- 辉夜石：紫晶碎片轮廓，夜紫转冷白 ----
    save(glorynight(), f"{out_core}/glorynight_stone.png")

    # ---- 竹纤维：原版线团轮廓 ----
    save(remap(V("item/string.png"), RAMPS["bamboo_fiber"]), f"{out_core}/bamboo_fiber.png")

    # ---- 钱包 / 执照 ----
    save(wallet(), f"{out_core}/wallet.png")
    save(license(), f"{out_society}/business_license.png")

    # ---- 盔甲物品图标 ----
    armor_src = {
        "bamboo_fiber": ("item/leather_%s.png", "bamboo_fiber"),
        "bamboo_alloy": ("item/chainmail_%s.png", "bamboo_al"),
        "aluminum_alloy": ("item/iron_%s.png", "aluminum_al"),
        "quartz": ("item/diamond_%s.png", "quartz"),
        "copper": ("item/iron_%s.png", "copper"),
    }
    pieces = ["helmet", "chestplate", "leggings", "boots"]
    for name, (tmpl, key) in armor_src.items():
        for piece in pieces:
            src = V(tmpl % piece)
            dst_dir = out_mc if name == "copper" else out_survival
            save(remap(src, RAMPS[key]), f"{dst_dir}/{name}_{piece}.png")

    # 两种防护服：胸甲轮廓
    save(remap(V("item/leather_chestplate.png"), RAMPS["suit_fabric"]),
         f"{out_survival}/protection_suit.png")
    save(remap(V("item/netherite_chestplate.png"), RAMPS["scorched"]),
         f"{out_survival}/scorched_suit.png")

    # ---- 穿戴模型贴图（64×32 两层）----
    layer_src = {
        "bamboo_fiber": "leather",
        "bamboo_alloy": "iron",
        "aluminum_alloy": "iron",
        "quartz": "diamond",
        "copper": "iron",
        "protection_suit": "leather",
        "scorched_suit": "netherite",
    }
    layer_key = {
        "bamboo_fiber": "bamboo_fiber",
        "bamboo_alloy": "bamboo_al",
        "aluminum_alloy": "aluminum_al",
        "quartz": "quartz",
        "copper": "copper",
        "protection_suit": "suit_fabric",
        "scorched_suit": "scorched",
    }
    for name, tmpl in layer_src.items():
        for layer in ("1", "2"):
            src = Image.open(VA(f"{tmpl}_layer_{layer}.png"))
            save(remap(src, RAMPS[layer_key[name]]),
                 f"{out_survival.rsplit('/textures', 1)[0]}/textures/models/armor/{name}_layer_{layer}.png")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--vanilla", required=True,
                    help="原版 assets/minecraft/textures 目录")
    ap.add_argument("--root", default=os.path.join(os.path.dirname(__file__), ".."),
                    help="仓库根目录")
    args = ap.parse_args()
    root = os.path.abspath(args.root)
    build(
        vanilla=args.vanilla,
        out_core=os.path.join(root, "steelcloud-core/src/main/resources/assets/steelcloud/textures/item"),
        out_survival=os.path.join(root, "steelcloud-survival/src/main/resources/assets/steelcloud-survival/textures/item"),
        out_mc=os.path.join(root, "steelcloud-survival/src/main/resources/assets/minecraft/textures/item"),
        out_society=os.path.join(root, "steelcloud-society/src/main/resources/assets/steelcloud-society/textures/item"),
    )
    print("done")


if __name__ == "__main__":
    main()
