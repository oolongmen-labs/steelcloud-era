"""资源生成：Phase A（铝系 + 盔甲）的 JSON 与占位贴图。"""
import json
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
CORE = "steelcloud-core/src/main/resources"
INDU = "steelcloud-industry/src/main/resources"
SURV = "steelcloud-survival/src/main/resources"


def write(rel, obj):
    p = ROOT / rel
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(json.dumps(obj, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def merge_lang(rel, entries):
    p = ROOT / rel
    data = json.loads(p.read_text(encoding="utf-8")) if p.exists() else {}
    data.update(entries)
    write(rel, data)


def png(rel, img):
    p = ROOT / rel
    p.parent.mkdir(parents=True, exist_ok=True)
    img.save(p, "PNG")


def gen_json():
    blocks = ["aluminum_ore", "deepslate_aluminum_ore", "aluminum_block", "aluminum_alloy_block"]
    for name in blocks:
        write(f"{CORE}/assets/steelcloud/blockstates/{name}.json", {"variants": {"": {"model": f"steelcloud:block/{name}"}}})
        write(f"{CORE}/assets/steelcloud/models/block/{name}.json", {"parent": "minecraft:block/cube_all", "textures": {"all": f"steelcloud:block/{name}"}})
        write(f"{CORE}/assets/steelcloud/models/item/{name}.json", {"parent": f"steelcloud:block/{name}"})
        write(f"{CORE}/data/steelcloud/loot_tables/blocks/{name}.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"steelcloud:{name}"}], "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    for name in ["aluminum_ingot", "aluminum_alloy_ingot"]:
        write(f"{CORE}/assets/steelcloud/models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"steelcloud:item/{name}"}})

    for ore in ["aluminum_ore", "deepslate_aluminum_ore"]:
        for suffix, typ, time in [("", "minecraft:smelting", 200), ("_blasting", "minecraft:blasting", 100)]:
            write(f"{CORE}/data/steelcloud/recipes/{ore}_to_aluminum_ingot{suffix}.json", {"type": typ, "ingredient": {"item": f"steelcloud:{ore}"}, "result": "steelcloud:aluminum_ingot", "experience": 0.7, "cookingtime": time})
    write(f"{CORE}/data/steelcloud/recipes/aluminum_block_from_ingots.json", {"type": "minecraft:crafting_shapeless", "ingredients": [{"item": "steelcloud:aluminum_ingot"}] * 9, "result": {"item": "steelcloud:aluminum_block", "count": 1}})
    write(f"{CORE}/data/steelcloud/recipes/aluminum_alloy_block_from_ingots.json", {"type": "minecraft:crafting_shapeless", "ingredients": [{"item": "steelcloud:aluminum_alloy_ingot"}] * 9, "result": {"item": "steelcloud:aluminum_alloy_block", "count": 1}})
    for rid, ing, blk in [("aluminum_ingot_from_block", "steelcloud:aluminum_ingot", "steelcloud:aluminum_block"), ("aluminum_alloy_ingot_from_block", "steelcloud:aluminum_alloy_ingot", "steelcloud:aluminum_alloy_block")]:
        write(f"{CORE}/data/steelcloud/recipes/{rid}.json", {"type": "minecraft:crafting_shapeless", "ingredients": [{"item": blk}], "result": {"item": ing, "count": 9}})
    write(f"{CORE}/data/steelcloud/recipes/aluminum_alloy_ingot.json", {"type": "minecraft:crafting_shaped", "pattern": ["AA", "AA"], "key": {"A": {"item": "steelcloud:aluminum_ingot"}}, "result": {"item": "steelcloud:aluminum_alloy_ingot"}})

    # 原版方块标签只在核心放一份：数据包不合并同路径文件，两个模块各放一份会互相覆盖。
    # 子模块的方块走 steelcloud: 命名空间下的子标签聚合；模块没装时子标签不存在，主标签里那一条自然为空。
    core_tag = [f"steelcloud:{n}" for n in blocks] + ["steelcloud:scorched_steel_block"]
    tag_conditions = [{"condition": "fabric:any_mod_loaded",
                       "values": ["steelcloud-industry", "steelcloud-survival"]}]
    module_tags = ["#steelcloud:blocks/pickaxe_industry",
                   "#steelcloud:blocks/pickaxe_industry_create",
                   "#steelcloud:blocks/pickaxe_survival"]
    write(f"{CORE}/data/minecraft/tags/blocks/mineable/pickaxe.json",
          {"replace": False, "values": core_tag + module_tags, "fabric:load_conditions": tag_conditions})
    stone_tags = ["#steelcloud:blocks/stone_tool_industry",
                  "#steelcloud:blocks/stone_tool_industry_create",
                  "#steelcloud:blocks/stone_tool_survival"]
    write(f"{CORE}/data/minecraft/tags/blocks/needs_stone_tool.json",
          {"replace": False, "values": core_tag + stone_tags, "fabric:load_conditions": tag_conditions})

    # 子模块的子标签：方块 id 与注册它们的模块一一对应，模块没装就不会有这份文件
    industry_blocks = ["copper_water_pipe", "drive_shaft", "flywheel", "hydraulic_press", "steam_engine_core"]
    industry_ids = [f"steelcloud-industry:{n}" for n in industry_blocks]
    write(f"{INDU}/data/steelcloud/tags/blocks/pickaxe_industry.json", {"replace": False, "values": industry_ids})
    write(f"{INDU}/data/steelcloud/tags/blocks/stone_tool_industry.json", {"replace": False, "values": industry_ids})
    # 联轴器要装 Create 才注册，单独挂条件，避免没装 Create 时标签里出现悬空 id
    create_cond = [{"condition": "fabric:mod_loaded", "modid": "create"}]
    coupling = ["steelcloud-industry:mechanical_coupling"]
    write(f"{INDU}/data/steelcloud/tags/blocks/pickaxe_industry_create.json",
          {"replace": False, "values": coupling, "fabric:load_conditions": create_cond})
    write(f"{INDU}/data/steelcloud/tags/blocks/stone_tool_industry_create.json",
          {"replace": False, "values": coupling, "fabric:load_conditions": create_cond})
    bamboo = ["steelcloud:bamboo_alloy_block"]
    write(f"{SURV}/data/steelcloud/tags/blocks/pickaxe_survival.json", {"replace": False, "values": bamboo})
    write(f"{SURV}/data/steelcloud/tags/blocks/stone_tool_survival.json", {"replace": False, "values": bamboo})

    write(f"{CORE}/data/steelcloud/worldgen/configured_feature/aluminum_ore.json", {"type": "minecraft:ore", "config": {"size": 9, "discard_chance_on_air_exposure": 0.0, "targets": [
        {"target": {"predicate_type": "minecraft:tag_match", "tag": "minecraft:stone_ore_replaceables"}, "state": {"Name": "steelcloud:aluminum_ore"}},
        {"target": {"predicate_type": "minecraft:tag_match", "tag": "minecraft:deepslate_ore_replaceables"}, "state": {"Name": "steelcloud:deepslate_aluminum_ore"}}]}})
    write(f"{CORE}/data/steelcloud/worldgen/placed_feature/aluminum_ore.json", {"feature": "steelcloud:aluminum_ore", "placement": [
        {"type": "minecraft:count", "count": 6}, {"type": "minecraft:in_square"},
        {"type": "minecraft:height_range", "height": {"type": "minecraft:trapezoid", "min_inclusive": {"absolute": -48}, "max_inclusive": {"absolute": 64}}},
        {"type": "minecraft:biome"}]})

    sets = ["bamboo_fiber", "bamboo_alloy", "aluminum_alloy", "quartz"]
    for mat in sets:
        for part in ["helmet", "chestplate", "leggings", "boots"]:
            name = f"{mat}_{part}"
            write(f"{SURV}/assets/steelcloud-survival/models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"steelcloud-survival:item/{name}"}})
    for name in ["protection_suit", "scorched_suit"]:
        write(f"{SURV}/assets/steelcloud-survival/models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"steelcloud-survival:item/{name}"}})
    for part in ["helmet", "chestplate", "leggings", "boots"]:
        name = f"copper_{part}"
        write(f"{SURV}/assets/minecraft/models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"minecraft:item/{name}"}})

    layouts = {"helmet": ["XXX", "X X"], "chestplate": ["X X", "XXX", "XXX"], "leggings": ["XXX", "X X", "X X"], "boots": ["X X", "X X"]}
    mats = {"bamboo_fiber": ("steelcloud-survival:bamboo_fiber", "steelcloud-survival"),
            "aluminum_alloy": ("steelcloud:aluminum_alloy_ingot", "steelcloud-survival"),
            "quartz": ("minecraft:quartz", "steelcloud-survival"),
            "copper": ("minecraft:copper_ingot", "minecraft")}
    for mat, (ing, ns) in mats.items():
        for part, pattern in layouts.items():
            rid = f"copper_{part}" if mat == "copper" else f"{mat}_{part}"
            write(f"{SURV}/data/{ns}/recipes/{rid}.json", {"type": "minecraft:crafting_shaped", "pattern": pattern, "key": {"X": {"item": ing}}, "result": {"item": f"{ns}:{rid}"}})

    for part in ["helmet", "chestplate", "leggings", "boots"]:
        write(f"{SURV}/data/steelcloud-survival/recipes/bamboo_alloy_{part}.json", {"type": "minecraft:crafting_shaped", "pattern": ["DAD", "ABA", "DAD"],
            "key": {"D": {"item": "minecraft:diamond"}, "A": {"item": "steelcloud-survival:bamboo_alloy_ingot"}, "B": {"item": f"steelcloud-survival:bamboo_fiber_{part}"}},
            "result": {"item": f"steelcloud-survival:bamboo_alloy_{part}"}})

    write(f"{SURV}/data/steelcloud-survival/recipes/protection_suit.json", {"type": "minecraft:crafting_shaped", "pattern": ["BMB", "MSM", "BMB"],
        "key": {"B": {"item": "steelcloud-survival:bamboo_fiber"}, "M": {"item": "steelcloud:hardened_copper_mesh"}, "S": {"item": "minecraft:leather_chestplate"}},
        "result": {"item": "steelcloud-survival:protection_suit"}})
    write(f"{SURV}/data/steelcloud-survival/recipes/scorched_suit.json", {"type": "minecraft:crafting_shaped", "pattern": [" S ", "SPS", " S "],
        "key": {"S": {"item": "steelcloud:scorched_steel_plate"}, "P": {"item": "steelcloud-survival:protection_suit"}},
        "result": {"item": "steelcloud-survival:scorched_suit"}})

    trimmable = []
    for mat in sets:
        trimmable += [f"steelcloud-survival:{mat}_{p}" for p in ["helmet", "chestplate", "leggings", "boots"]]
    write(f"{SURV}/data/minecraft/tags/items/trimmable_armor.json", {"replace": False, "values": trimmable})

    merge_lang(f"{CORE}/assets/steelcloud/lang/zh_cn.json", {"block.steelcloud.aluminum_ore": "铝矿石", "block.steelcloud.deepslate_aluminum_ore": "深板岩铝矿石", "block.steelcloud.aluminum_block": "铝块", "block.steelcloud.aluminum_alloy_block": "铝合金块", "item.steelcloud.aluminum_ingot": "铝锭", "item.steelcloud.aluminum_alloy_ingot": "铝合金锭"})
    merge_lang(f"{CORE}/assets/steelcloud/lang/en_us.json", {"block.steelcloud.aluminum_ore": "Aluminum Ore", "block.steelcloud.deepslate_aluminum_ore": "Deepslate Aluminum Ore", "block.steelcloud.aluminum_block": "Block of Aluminum", "block.steelcloud.aluminum_alloy_block": "Block of Aluminum Alloy", "item.steelcloud.aluminum_ingot": "Aluminum Ingot", "item.steelcloud.aluminum_alloy_ingot": "Aluminum Alloy Ingot"})

    zh = {"bamboo_fiber": "竹纤维", "bamboo_alloy": "竹合金", "aluminum_alloy": "铝合金", "quartz": "石英"}
    en = {"bamboo_fiber": "Bamboo Fiber", "bamboo_alloy": "Bamboo Alloy", "aluminum_alloy": "Aluminum Alloy", "quartz": "Quartz"}
    zp = {"helmet": "头盔", "chestplate": "胸甲", "leggings": "护腿", "boots": "靴子"}
    ep = {"helmet": "Helmet", "chestplate": "Chestplate", "leggings": "Leggings", "boots": "Boots"}
    zh_armor = {f"item.steelcloud-survival.{m}_{p}": zh[m] + zp[p] for m in zh for p in zp}
    en_armor = {f"item.steelcloud-survival.{m}_{p}": en[m] + " " + ep[p] for m in en for p in ep}
    zh_armor["item.steelcloud-survival.protection_suit"] = "普通防护服"
    zh_armor["item.steelcloud-survival.scorched_suit"] = "烧钢防护服"
    en_armor["item.steelcloud-survival.protection_suit"] = "Protection Suit"
    en_armor["item.steelcloud-survival.scorched_suit"] = "Scorched Steel Suit"
    merge_lang(f"{SURV}/assets/steelcloud-survival/lang/zh_cn.json", zh_armor)
    merge_lang(f"{SURV}/assets/steelcloud-survival/lang/en_us.json", en_armor)
    merge_lang(f"{SURV}/assets/minecraft/lang/zh_cn.json", {f"item.minecraft.copper_{p}": "铜" + zp[p] for p in zp})
    merge_lang(f"{SURV}/assets/minecraft/lang/en_us.json", {f"item.minecraft.copper_{p}": "Copper " + ep[p] for p in ep})


def icon(base, dark, light):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.rectangle([2, 2, 13, 13], fill=base + (255,), outline=dark + (255,))
    d.line([3, 3, 12, 12], fill=light + (255,))
    return img


def armor_icon(base, dark, light, part):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    if part == "helmet":
        d.rectangle([3, 4, 12, 9], fill=base + (255,), outline=dark + (255,))
        d.rectangle([4, 10, 6, 12], fill=base + (255,), outline=dark + (255,))
        d.rectangle([9, 10, 11, 12], fill=base + (255,), outline=dark + (255,))
        d.line([6, 5, 9, 5], fill=light + (255,))
    elif part == "chestplate":
        d.rectangle([3, 4, 12, 12], fill=base + (255,), outline=dark + (255,))
        d.rectangle([1, 5, 3, 8], fill=base + (255,), outline=dark + (255,))
        d.rectangle([12, 5, 14, 8], fill=base + (255,), outline=dark + (255,))
        d.line([7, 5, 7, 11], fill=dark + (255,))
    elif part == "leggings":
        d.rectangle([3, 3, 12, 6], fill=base + (255,), outline=dark + (255,))
        d.rectangle([3, 6, 7, 13], fill=base + (255,), outline=dark + (255,))
        d.rectangle([8, 6, 12, 13], fill=base + (255,), outline=dark + (255,))
    else:
        d.rectangle([3, 6, 6, 13], fill=base + (255,), outline=dark + (255,))
        d.rectangle([9, 6, 12, 13], fill=base + (255,), outline=dark + (255,))
    return img


def armor_layer(base, dark, light, variant):
    img = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 63, 31], fill=base + (255,))
    for y in range(0, 32, 8):
        d.line([0, y, 63, y], fill=dark + (255,))
    if variant == 2:
        d.rectangle([16, 16, 39, 31], fill=(0, 0, 0, 0))
    else:
        d.line([0, 30, 63, 30], fill=dark + (255,))
        d.line([0, 1, 63, 1], fill=light + (255,))
    return img


COLORS = {
    "bamboo_fiber": ((200, 190, 120), (140, 130, 70), (230, 220, 160)),
    "bamboo_alloy": ((150, 170, 90), (95, 115, 50), (190, 205, 130)),
    "aluminum_alloy": ((205, 210, 216), (150, 155, 165), (240, 244, 250)),
    "quartz": ((235, 228, 220), (185, 175, 168), (255, 252, 248)),
    "copper": ((210, 130, 90), (155, 85, 55), (240, 165, 125)),
}
SUITS = {"protection_suit": ((120, 105, 80), (75, 62, 45), (160, 145, 110)),
         "scorched_suit": ((85, 70, 60), (50, 40, 34), (120, 100, 85))}


def gen_png():
    png(f"{CORE}/assets/steelcloud/textures/block/aluminum_ore.png", icon((175, 178, 182), (135, 138, 142), (215, 218, 222)))
    png(f"{CORE}/assets/steelcloud/textures/block/deepslate_aluminum_ore.png", icon((80, 80, 84), (50, 50, 54), (160, 163, 168)))
    png(f"{CORE}/assets/steelcloud/textures/block/aluminum_block.png", icon((215, 218, 224), (170, 172, 178), (245, 247, 250)))
    png(f"{CORE}/assets/steelcloud/textures/block/aluminum_alloy_block.png", icon((195, 200, 208), (150, 155, 163), (230, 235, 242)))
    png(f"{CORE}/assets/steelcloud/textures/item/aluminum_ingot.png", icon((205, 210, 216), (150, 155, 165), (240, 244, 250)))
    png(f"{CORE}/assets/steelcloud/textures/item/aluminum_alloy_ingot.png", icon((190, 196, 206), (140, 146, 156), (225, 232, 240)))

    for mat, (b, dk, lt) in COLORS.items():
        for part in ["helmet", "chestplate", "leggings", "boots"]:
            png(f"{SURV}/assets/steelcloud-survival/textures/item/{mat}_{part}.png", armor_icon(b, dk, lt, part))
        for v in (1, 2):
            png(f"{SURV}/assets/steelcloud-survival/textures/models/armor/{mat}_layer_{v}.png", armor_layer(b, dk, lt, v))
    for name, (b, dk, lt) in SUITS.items():
        png(f"{SURV}/assets/steelcloud-survival/textures/item/{name}.png", armor_icon(b, dk, lt, "chestplate"))
    for part in ["helmet", "chestplate", "leggings", "boots"]:
        b, dk, lt = COLORS["copper"]
        png(f"{SURV}/assets/minecraft/textures/item/copper_{part}.png", armor_icon(b, dk, lt, part))


if __name__ == "__main__":
    gen_json()
    gen_png()
    print("phase A assets generated")
