# 钢云铸币贴图与 CustomModelData 对应

所有贴图都是 16×16，由 `tools/gen_currency_textures.py` 生成（可随时重跑覆盖）。
改贴图时先改脚本里的配色，再重新生成，别直接改 PNG——否则下次重跑会被覆盖回去。

| 面额 | CustomModelData | 模型 | 贴图 | 环色（冶炼阶梯） |
| --- | --- | --- | --- | --- |
| （无面额兜底） | – | `cast_coin.json` | `cast_coin.png` | 铁灰 |
| 1 | 1 | `cast_coin_1.json` | `cast_coin_1.png` | 铁灰 |
| 5 | 5 | `cast_coin_5.json` | `cast_coin_5.png` | 铜橙 |
| 10 | 10 | `cast_coin_10.json` | `cast_coin_10.png` | 黄铜 |
| 20 | 20 | `cast_coin_20.json` | `cast_coin_20.png` | 青铜绿 |
| 50 | 50 | `cast_coin_50.json` | `cast_coin_50.png` | 银白 |
| 100 | 100 | `cast_coin_100.json` | `cast_coin_100.png` | 钨蓝 |

- 币面统一磨砂钢色（`FACE` / `FACE_L` / `FACE_D` / `OUTLINE` 四组色阶），只有外环换色，避免「一叠钱五颜六色」。
- 面额越高，外环越厚（`RINGS` 表里按档位递增），16×16 下也能靠颜色 + 厚度分出面额。
- `cast_coin.json` 的 `overrides` 按面额**升序**排列，Minecraft 取「最后一个命中的」，所以高面额会赢。
- 钱包贴图 `wallet.png` 同在 `assets/steelcloud/textures/item/`，不在本表内。
