#!/usr/bin/env python3
"""生成「钢制传动轴·运转中」的动画贴图与对应模型。

原版方块模型不能逐帧旋转，圆柱形轴又是中心对称、转起来看不出来，
所以运转状态改用一张 4 帧循环滚动的贴图：一段亮铜色高光沿着轴向走，
玩家一眼就能区分「在转」和「停着」。

产出：
  assets/steelcloud-industry/textures/block/drive_shaft_on.png        4 帧竖排
  assets/steelcloud-industry/textures/block/drive_shaft_on.png.mcmeta 播放节奏
  assets/steelcloud-industry/models/block/drive_shaft_{core,arm,arm_up}_on.json

用法：
  python3 tools/gen_drive_shaft_spin.py
"""
from __future__ import annotations

import json
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "steelcloud-industry/src/main/resources/assets/steelcloud-industry"
TEX = ASSETS / "textures/block"
MODELS = ASSETS / "models/block"

FRAMES = 4

# 高光（提亮的铜）与暗环，用来做「流动」的视觉信号
HILITE = (246, 206, 128)
HILITE_DIM = (226, 168, 88)


def build_animated() -> Image.Image:
    base = Image.open(TEX / "drive_shaft.png").convert("RGBA")
    strip = Image.new("RGBA", (16, 16 * FRAMES), (0, 0, 0, 0))
    for frame in range(FRAMES):
        shot = base.copy()
        px = shot.load()
        for y in range(16):
            # 两像素宽的亮带，每帧下移一格，形成沿轴滚动的环
            if y == (frame * 4) % 16 or y == (frame * 4 + 1) % 16:
                for x in range(3, 13):
                    r, g, b, a = px[x, y]
                    if a == 0:
                        continue
                    px[x, y] = HILITE + (255,) if (r + g + b) > 320 else HILITE_DIM + (255,)
        strip.paste(shot, (0, frame * 16))
    return strip


def write_models() -> None:
    """把静态模型复制一份，只把贴图换成动画贴图。"""
    pairs = {
        "drive_shaft_core.json": "drive_shaft_core_on.json",
        "drive_shaft_arm.json": "drive_shaft_arm_on.json",
        "drive_shaft_arm_up.json": "drive_shaft_arm_up_on.json",
    }
    for source_name, target_name in pairs.items():
        data = json.loads((MODELS / source_name).read_text(encoding="utf-8"))
        textures = data.get("textures", {})
        for key, value in list(textures.items()):
            if value.endswith(":block/drive_shaft"):
                textures[key] = "steelcloud-industry:block/drive_shaft_on"
        data["textures"] = textures
        (MODELS / target_name).write_text(
            json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def main() -> None:
    TEX.mkdir(parents=True, exist_ok=True)
    build_animated().save(TEX / "drive_shaft_on.png")
    meta = {
        "animation": {
            "frametime": 2,
            "interpolate": False,
            "frames": list(range(FRAMES)),
        }
    }
    (TEX / "drive_shaft_on.png.mcmeta").write_text(
        json.dumps(meta, indent=2) + "\n", encoding="utf-8")
    write_models()
    print("wrote drive_shaft_on.png (%dx%d), mcmeta and 3 models" % (16, 16 * FRAMES))


if __name__ == "__main__":
    main()
