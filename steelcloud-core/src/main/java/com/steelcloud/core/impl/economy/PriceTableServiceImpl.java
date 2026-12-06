package com.steelcloud.core.impl.economy;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.steelcloud.core.api.economy.PriceTableService;
import com.steelcloud.core.impl.SteelCloudCore;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;

/**
 * 政府物价表：只读，来自 {@code /data/steelcloud/prices.json}。
 *
 * <pre>
 * {
 *   "version": "1.0.0",
 *   "items": {
 *     "minecraft:iron_ingot": { "buy": 24, "sell": 12 }
 *   },
 *   "banned": ["minecraft:bedrock"]
 * }
 * </pre>
 *
 * <p>{@code buy} = 政府卖给玩家的单价，{@code sell} = 政府从玩家收购的单价。
 * 政府不参考市场成交价，价格表就是终价；企业自定价由企业柜台另行提供。
 */
public class PriceTableServiceImpl implements PriceTableService {
    private static final String RESOURCE = "/data/steelcloud/prices.json";

    private final Map<Identifier, long[]> prices = new HashMap<>();
    private final Set<Identifier> banned = new HashSet<>();
    private String version = "0.0.0";

    public PriceTableServiceImpl() {
        reload();
    }

    /** 重新读表；供 {@code /steelcloud reload} 之类的入口调用。 */
    public final void reload() {
        prices.clear();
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
                long sell = obj.has("sell") ? obj.get("sell").getAsLong() : 0L;
                prices.put(id, new long[]{Math.max(0L, buy), Math.max(0L, sell)});
            }
            if (root.has("banned")) {
                for (JsonElement element : root.getAsJsonArray("banned")) {
                    Identifier id = Identifier.tryParse(element.getAsString());
                    if (id != null) {
                        banned.add(id);
                    }
                }
            }
            SteelCloudCore.LOGGER.info("物价表已加载：{} 项 / 禁售 {} 项（v{}）",
                    prices.size(), banned.size(), version);
        } catch (Exception e) {
            SteelCloudCore.LOGGER.warn("读取物价表失败：{}", e.toString());
        }
    }

    @Override
    public OptionalLong getBuyPrice(ItemStack stack) {
        return stack == null || stack.isEmpty() ? OptionalLong.empty() : price(stack.getItem(), 0);
    }

    @Override
    public OptionalLong getSellPrice(ItemStack stack) {
        return stack == null || stack.isEmpty() ? OptionalLong.empty() : price(stack.getItem(), 1);
    }

    @Override
    public boolean isTradeable(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        Identifier id = Registries.ITEM.getId(stack.getItem());
        if (banned.contains(id)) {
            return false;
        }
        long[] entry = prices.get(id);
        return entry != null && (entry[0] > 0L || entry[1] > 0L);
    }

    @Override
    public String getTableVersion() {
        return version;
    }

    /** 该物品在表里有没有条目（不管买卖价为不为 0）。 */
    public boolean contains(Item item) {
        return prices.containsKey(Registries.ITEM.getId(item));
    }

    private OptionalLong price(Item item, int index) {
        Identifier id = Registries.ITEM.getId(item);
        if (banned.contains(id)) {
            return OptionalLong.empty();
        }
        long[] entry = prices.get(id);
        if (entry == null || entry[index] <= 0L) {
            return OptionalLong.empty();
        }
        return OptionalLong.of(entry[index]);
    }
}
