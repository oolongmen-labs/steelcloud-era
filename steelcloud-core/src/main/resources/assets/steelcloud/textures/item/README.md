# 钢云币贴图与 CustomModelData 对应

所有贴图都是 16×16，由 `tools/gen_currency_textures.py` 生成（可随时重跑覆盖）。
这套图沿用改名前的原外观（当时叫彩虹币），只换了文件名与命名空间，画面未改。

| 面额 | CustomModelData | 模型 | 贴图 | 环色 |
| --- | --- | --- | --- | --- |
| （无面额兜底） | – | `coin.json` | `coin.png` | 青（同 1 面额） |
| 1 | 1 | `coin_1.json` | `coin_1.png` | 青 |
| 5 | 5 | `coin_5.json` | `coin_5.png` | 草绿 |
| 10 | 10 | `coin_10.json` | `coin_10.png` | 黄绿 |
| 20 | 20 | `coin_20.json` | `coin_20.png` | 橙 |
| 50 | 50 | `coin_50.json` | `coin_50.png` | 红 |
| 100 | 100 | `coin_100.json` | `coin_100.png` | 紫 |

- 金面彩环：金芯（基色 / 高光 / 暗部 / 描边四阶）+ 外圈彩环，环色就是面额标识，不靠亮度叠暗（深色档在背包里会糊成脏斑）。
- 1px 深色描边、光源固定左上、每张 6~9 色、不做整块对角渐变，与原版物品图同一套约束。
- 金芯上的菱形刻记是唯一装饰，不加文字或数字（16px 下认不出来，面额看提示框）。
- `coin.json` 的 `overrides` 按面额**升序**排列，Minecraft 取「最后一个命中的」，所以高面额会赢。
- 钱包贴图 `wallet.png` 同在 `assets/steelcloud/textures/item/`；它和营业执照（`steelcloud-society`）有手工微调，脚本默认不覆盖，需 `python3 tools/gen_currency_textures.py --with-wallet-license`。
