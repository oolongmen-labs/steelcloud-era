package com.steelcloud.core.impl.economy;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.steelcloud.core.api.economy.PriceTableExtension;
import com.steelcloud.core.api.economy.PriceTableService;
import com.steelcloud.core.impl.SteelCloudCore;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.Identifier;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;

/**
 * 政府物价表：只读，来自 {@code /data/steelcloud/prices.json}。
 *
 * <pre>
 * {
 *   "version": "1.0.0",
 *   "items": { "minecraft:iron_ingot": { "buy": 40 } },
 *   "tag_prices": { "minecraft:logs": { "buy": 8 } },
 *   "banned": ["minecraft:bedrock"]
 * }
 * </pre>
 *
 * <p>只写买价 {@code buy}（政府卖给玩家）。收购价一律是它的 90%（向下取整），
 * 规则写在代码里而不是数据里，避免有人把收购价配得比卖价还高。
 * {@code tag_prices} 是物品标签的兜底价：表里没有单件条目时，按它所属的标签取价
 * （原木、木板、羊毛这类整族同价的物品不必逐件列）。
 */
public class PriceTableServiceImpl implements PriceTableService, PriceTableExtension {
    private static final String RESOURCE = "/data/steelcloud/prices.json";
    /** 收购价 = 卖价 × 90%（向下取整）。 */
    private static final long SELL_PERCENT = 90L;

    private final Map<Identifier, Long> buyPrices = new HashMap<>();
    /** 显式收购价覆盖：>0 生效，-1 表示「只卖不收」（数据里写 sell=-1）。 */
    private final Map<Identifier, Long> sellOverrides = new HashMap<>();
    /** 每个游戏日的成交件数上限；没配的方向不进表，交给金额折算。 */
    private final Map<Identifier, Integer> dailyCapBuy = new HashMap<>();
    private final Map<Identifier, Integer> dailyCapSell = new HashMap<>();
    private final Map<TagKey<Item>, Long> tagPrices = new HashMap<>();
    private final Set<Identifier> banned = new HashSet<>();
    /** 其它模组运行期补的价：不随 reload 清空，且优先于数据文件。 */
    private final Map<Identifier, Long> runtimeItemPrices = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<TagKey<Item>, Long> runtimeTagPrices = new java.util.concurrent.ConcurrentHashMap<>();
    private String version = "0.0.0";

    public PriceTableServiceImpl() {
        reload();
    }

    /** 重新读表；供重载入口调用。 */
    public final void reload() {
        buyPrices.clear();
        dailyCapBuy.clear();
        dailyCapSell.clear();
        tagPrices.clear();
        banned.clear();
        try (InputStream in = PriceTableServiceImpl.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                SteelCloudCore.LOGGER.warn("缺少物价表 {}，政府将无货可售", RESOURCE);
                return;
            }
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            version = root.has("version") ? root.get("version").getAsString() : "0.0.0";
            JsonObject items = root.has("items") ? root.getAsJsonObject("items") : new JsonObject();
            for (Map.Entry<String, JsonElement> entry : items.entrySet()) {
                Identifier id = Identifier.tryParse(entry.getKey());
                if (id == null || !(entry.getValue() instanceof JsonObject obj)) {
                    continue;
                }
                long buy = obj.has("buy") ? obj.get("buy").getAsLong() : 0L;
                if (buy > 0L) {
                    buyPrices.put(id, buy);
                }
                if (obj.has("sell")) {
                    sellOverrides.put(id, obj.get("sell").getAsLong());
                }
                if (obj.has("daily_cap")) {
                    readDailyCap(id, obj.get("daily_cap"));
                }
            }
            JsonObject tags = root.has("tag_prices") ? root.getAsJsonObject("tag_prices") : new JsonObject();
            for (Map.Entry<String, JsonElement> entry : tags.entrySet()) {
                Identifier id = Identifier.tryParse(entry.getKey());
                if (id == null || !(entry.getValue() instanceof JsonObject obj)) {
                    continue;
                }
                long buy = obj.has("buy") ? obj.get("buy").getAsLong() : 0L;
                if (buy > 0L) {
                    tagPrices.put(TagKey.of(RegistryKeys.ITEM, id), buy);
                }
            }
            if (root.has("banned")) {
                for (JsonElement element : root.getAsJsonArray("banned")) {
                    Identifier id = Identifier.tryParse(element.getAsString());
                    if (id != null) {
                        banned.add(id);
                    }
                }
            }
            SteelCloudCore.LOGGER.info("物价表已加载：{} 项 + {} 组标签价 + {} 项显式收购价 + {} 项每日件数上限 / 禁售 {} 项（v{}，默认收购价=卖价×{}%）",
                    buyPrices.size(), tagPrices.size(), sellOverrides.size(),
                    dailyCapBuy.size() + dailyCapSell.size(), banned.size(), version, SELL_PERCENT);
        } catch (Exception e) {
            SteelCloudCore.LOGGER.warn("读取物价表失败：{}", e.toString());
        }
    }

    /** {@code daily_cap} 可以是一个数（买卖同额）或 {@code {"buy": a, "sell": b}}；负数/缺省 = 不限额。 */
    private void readDailyCap(Identifier id, JsonElement element) {
        if (element.isJsonPrimitive()) {
            int both = element.getAsInt();
            if (both >= 0) {
                dailyCapBuy.put(id, both);
                dailyCapSell.put(id, both);
            }
            return;
        }
        if (!element.isJsonObject()) {
            return;
        }
        JsonObject obj = element.getAsJsonObject();
        if (obj.has("buy")) {
            int buy = obj.get("buy").getAsInt();
            if (buy >= 0) {
                dailyCapBuy.put(id, buy);
            }
        }
        if (obj.has("sell")) {
            int sell = obj.get("sell").getAsInt();
            if (sell >= 0) {
                dailyCapSell.put(id, sell);
            }
        }
    }

    @Override
    public OptionalInt getDailyCap(ItemStack stack, boolean buy) {
        if (stack == null || stack.isEmpty()) {
            return OptionalInt.empty();
        }
        Integer cap = (buy ? dailyCapBuy : dailyCapSell).get(Registries.ITEM.getId(stack.getItem()));
        return cap == null ? OptionalInt.empty() : OptionalInt.of(cap);
    }

    @Override
    public OptionalLong getBuyPrice(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return OptionalLong.empty();
        }
        long buy = buyPrice(stack.getItem());
        return buy > 0L ? OptionalLong.of(buy) : OptionalLong.empty();
    }

    @Override
    public OptionalLong getSellPrice(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return OptionalLong.empty();
        }
        Item item = stack.getItem();
        Long override = sellOverrides.get(Registries.ITEM.getId(item));
        if (override != null) {
            return override > 0L ? OptionalLong.of(override) : OptionalLong.empty();
        }
        long buy = buyPrice(item);
        if (buy <= 0L) {
            return OptionalLong.empty();
        }
        long sell = buy * SELL_PERCENT / 100L;
        return sell > 0L ? OptionalLong.of(sell) : OptionalLong.empty();
    }

    @Override
    public boolean isTradeable(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        return getBuyPrice(stack).isPresent() || getSellPrice(stack).isPresent();
    }

    @Override
    public String getTableVersion() {
        return version;
    }

    /** 该物品有没有价（含标签兜底价）。 */
    public boolean contains(Item item) {
        return buyPrice(item) > 0L;
    }

    @Override
    public void addItemPrice(Identifier itemId, long buy) {
        if (itemId == null) {
            return;
        }
        if (buy <= 0L) {
            runtimeItemPrices.remove(itemId);
        } else {
            runtimeItemPrices.put(itemId, buy);
        }
    }

    @Override
    public void addItemPrice(Identifier itemId, long buy, long sell) {
        addItemPrice(itemId, buy);
        if (itemId == null || buy <= 0L) {
            return;
        }
        if (sell > 0L) {
            sellOverrides.put(itemId, sell);
        } else if (sell == -1L) {
            sellOverrides.put(itemId, -1L);
        } else {
            sellOverrides.remove(itemId);
        }
    }

    @Override
    public void addTagPrice(TagKey<Item> tag, long buy) {
        if (tag == null) {
            return;
        }
        if (buy <= 0L) {
            runtimeTagPrices.remove(tag);
        } else {
            runtimeTagPrices.put(tag, buy);
        }
    }

    @Override
    public boolean removeItemPrice(Identifier itemId) {
        if (itemId == null) {
            return false;
        }
        sellOverrides.remove(itemId);
        return runtimeItemPrices.remove(itemId) != null;
    }

    private long buyPrice(Item item) {
        Identifier id = Registries.ITEM.getId(item);
        if (banned.contains(id)) {
            return 0L;
        }
        Long runtime = runtimeItemPrices.get(id);
        if (runtime != null) {
            return runtime;
        }
        Long direct = buyPrices.get(id);
        if (direct != null) {
            return direct;
        }
        if (tagPrices.isEmpty() && runtimeTagPrices.isEmpty()) {
            return 0L;
        }
        var entry = item.getRegistryEntry();
        for (Map.Entry<TagKey<Item>, Long> tag : runtimeTagPrices.entrySet()) {
            if (entry.isIn(tag.getKey())) {
                return tag.getValue();
            }
        }
        for (Map.Entry<TagKey<Item>, Long> tag : tagPrices.entrySet()) {
            if (entry.isIn(tag.getKey())) {
                return tag.getValue();
            }
        }
        return 0L;
    }
}
