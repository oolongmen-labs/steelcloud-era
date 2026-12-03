# 彩虹币贴图

按面额各一张 16×16 贴图，由物品模型 `assets/caihongcity/models/item/chb.json` 的
`custom_model_data` overrides 选中（面额值 = CustomModelData）。

- `chb.png`：基础模型，给没有 CustomModelData 的旧纸币 / 别的模组造的纸币用，外观同 1 面额
- `chb_1` / `chb_5` / `chb_10` / `chb_20` / `chb_50` / `chb_100`：金面彩环币

## 设计约定

- **面额靠环色区分，不靠亮度**：环色按彩虹光谱排 青 → 草绿 → 黄绿 → 橙 → 红 → 紫，
  六枚排开就是一条彩虹，与「彩虹币」这个名字对得上；旧的「越高越黑」方案已淘汰，
  因为深色档在背包里会糊成一块脏斑。
- **原版风格约束**：1px 深色描边、光源固定左上、每张图 6~9 种颜色、不用整块对角渐变。
- 金芯上的菱形刻记是唯一的装饰，别再加文字或数字——16px 下认不出来，面额看提示框即可。

## 生成方式

```bash
python3 tools/gen_currency_textures.py
```

改面额阶梯只改脚本里的 `RINGS` 表（每档四色：基色 / 高光 / 暗部 / 描边），跑一遍重出全部图。

注意：`assets/caihongcity/` 这个名字空间与彩虹市（caihongcity-currency）共用，
同一路径只能有一个来源，两边都在 ship 的话会互相覆盖——见 `docs/CURRENCY_NBT.md`。
改这里的图时，彩虹市仓库的同名文件要一起换，否则装了两边的整合包里会出现「同一个物品两种外观」。
