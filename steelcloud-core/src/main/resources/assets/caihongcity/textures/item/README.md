# 彩虹币贴图

按面额各一张 16×16 贴图，由物品模型 `assets/caihongcity/models/item/chb.json` 的
`custom_model_data` overrides 选中（面额值 = CustomModelData）。

- `chb.png`：基础模型，给没有 CustomModelData 的旧纸币 / 别的模组造的纸币用，外观同 1 面额
- `chb_1` / `chb_5` / `chb_10` / `chb_20` / `chb_50` / `chb_100`：面额越高主色越深、币芯越小（边越厚）

生成方式（脚本用了 Pillow，没进仓库，改面额阶梯时照着重画即可）：

```python
# 外圈暗边 + 主色圆面 + 上左亮弧 + 内圈 + 中心菱形记号
# 面额 1 → (255,233,168) … 面额 100 → (138,90,34)，逐级压暗 5%，币芯半径逐级缩 0.4px
```

注意：`assets/caihongcity/` 这个名字空间与彩虹市（caihongcity-currency）共用，
同一路径只能有一个来源，两边都在 ship 的话会互相覆盖——见 `docs/CURRENCY_NBT.md`。
