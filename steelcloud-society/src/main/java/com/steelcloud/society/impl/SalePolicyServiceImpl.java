package com.steelcloud.society.impl;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.core.api.currency.CurrencyService;
import com.steelcloud.core.api.market.SalePolicyService;
import com.steelcloud.society.SocietyConfig;
import com.steelcloud.society.SteelCloudSociety;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.Identifier;

import java.io.InputStreamReader;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;

/**
 * 白名单策略实现：默认不售，只有三个来源明确列出的物品才可能上架：
 * 内置数据文件、玩家配置文件、其它模组注册的判定器。
 * 货币 / 钱包 / 附魔属于硬性拒绝，在白名单之上兜底。
 */
public class SalePolicyServiceImpl implements SalePolicyService {
    /** 模组内置名单（在 jar 内，玩家改不了，但可被配置或 API 追加）。 */
    private static final String BUILTIN_RESOURCE = "/data/steelcloud-society/sale_whitelist.json";

    private record Source(Identifier key, int priority, Predicate<ItemStack> test) {}

    private final Set<Identifier> items = new LinkedHashSet<>();
    private final Set<Identifier> tags = new LinkedHashSet<>();
    private final List<String> keywords = new ArrayList<>();
    private final Map<Identifier, Source> sources = new LinkedHashMap<>();

    private boolean loaded;

    /** 由模块初始化调用。 */
    public void init() {
        reload();
    }

    @Override
    public int reload() {
        items.clear();
        tags.clear();
        keywords.clear();
        loadBuiltin();
        loadConfig();
        loaded = true;
        SteelCloudSociety.logInfo("白名单已加载：物品 " + items.size() + " / 标签 " + tags.size()
                + " / 关键词 " + keywords.size() + " / 外部来源 " + sources.size());
        return items.size();
    }

    private void loadBuiltin() {
        try (var in = SalePolicyServiceImpl.class.getResourceAsStream(BUILTIN_RESOURCE)) {
            if (in == null) {
                SteelCloudSociety.logWarn("缺少内置白名单 " + BUILTIN_RESOURCE + "，只依赖配置文件与 API");
                return;
            }
            JsonObject json = JsonParser.parseReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            readJson(json, items, tags, keywords);
        } catch (Exception e) {
            SteelCloudSociety.logWarn("读取内置白名单失败：" + e);
        }
    }

    private void loadConfig() {
        String fileName = SocietyConfig.get().saleWhitelistConfigFile;
        Path path = FabricLoader.getInstance().getConfigDir().resolve(fileName);
        try {
            if (!Files.exists(path)) {
                writeTemplate(path);
                SteelCloudSociety.logInfo("已生成白名单模板 " + fileName + "，填好后执行 /steelcloud society policy reload");
                return;
            }
            try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                readJson(json, items, tags, keywords);
            }
        } catch (Exception e) {
            SteelCloudSociety.logWarn("读取白名单配置失败：" + e);
        }
    }

    private static void writeTemplate(Path path) {
        String template = """
                {
                  "_comment": "在 items 里追加允许售卖的物品 id；tags 里写物品标签 id；keywords 匹配物品路径关键词。本文件与模组内置白名单合并，追加即可。",
                  "items": [
                  ],
                  "tags": [
                  ],
                  "keywords": [
                  ]
                }
                """;
        try {
            Files.createDirectories(path.getParent());
            try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                writer.write(template);
            }
        } catch (Exception e) {
            SteelCloudSociety.logWarn("写入白名单模板失败：" + e);
        }
    }

    private static void readJson(JsonObject json, Set<Identifier> itemsOut,
                                 Set<Identifier> tagsOut, List<String> keywordsOut) {
        for (String s : readStrings(json, "items")) {
            Identifier id = Identifier.tryParse(s);
            if (id == null) {
                SteelCloudSociety.logWarn("白名单里有非法物品 id：" + s);
                continue;
            }
            itemsOut.add(id);
        }
        for (String s : readStrings(json, "tags")) {
            Identifier id = Identifier.tryParse(s);
            if (id == null) {
                SteelCloudSociety.logWarn("白名单里有非法标签 id：" + s);
                continue;
            }
            tagsOut.add(id);
        }
        keywordsOut.addAll(readStrings(json, "keywords"));
    }

    private static List<String> readStrings(JsonObject json, String key) {
        List<String> out = new ArrayList<>();
        JsonArray arr = json.getAsJsonArray(key);
        if (arr == null) {
            return out;
        }
        arr.forEach(e -> {
            String s = e.getAsString().trim();
            if (!s.isEmpty()) {
                out.add(s);
            }
        });
        return out;
    }

    // ---- 判定 ----

    @Override
    public boolean isWhitelisted(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        ensureLoaded();
        Identifier id = Registries.ITEM.getId(stack.getItem());
        if (items.contains(id)) {
            return true;
        }
        for (String keyword : keywords) {
            if (id.getPath().contains(keyword)) {
                return true;
            }
        }
        for (TagKey<Item> tag : stack.streamTags().toList()) {
            if (tags.contains(tag.id())) {
                return true;
            }
        }
        for (Source source : sources.values()) {
            if (source.test.test(stack)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean isSellable(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        if (isCurrencyItem(stack) || isWallet(stack) || isEnchanted(stack)) {
            return false;
        }
        return isWhitelisted(stack);
    }

    private void ensureLoaded() {
        if (!loaded) {
            reload();
        }
    }

    private static boolean isCurrencyItem(ItemStack stack) {
        CurrencyService currency = SteelCloudServices.get(CurrencyService.class);
        for (var spec : currency.getAllCurrencies()) {
            if (spec.matchesItem(stack.getItem())) {
                return true;
            }
        }
        return false;
    }

    private static boolean isWallet(ItemStack stack) {
        return Registries.ITEM.getId(stack.getItem()).getPath().endsWith("wallet");
    }

    private static boolean isEnchanted(ItemStack stack) {
        return stack.hasEnchantments() || stack.isOf(Items.ENCHANTED_BOOK);
    }

    // ---- 注册接口 ----

    @Override
    public void registerSource(Identifier key, int priority, Predicate<ItemStack> test) {
        sources.put(key, new Source(key, priority, test));
    }

    @Override
    public boolean unregisterSource(Identifier key) {
        return sources.remove(key) != null;
    }

    @Override
    public void addItem(Identifier itemId) {
        if (itemId != null) {
            items.add(itemId);
        }
    }

    @Override
    public boolean removeItem(Identifier itemId) {
        return itemId != null && items.remove(itemId);
    }

    @Override
    public Set<Identifier> whitelistedItems() {
        ensureLoaded();
        return new TreeSet<>(items);
    }

    // ---- 调试 ----

    public Set<Identifier> whitelistedTags() {
        ensureLoaded();
        return new TreeSet<>(tags);
    }

    public List<String> whitelistedKeywords() {
        ensureLoaded();
        return List.copyOf(keywords);
    }

    public Set<Identifier> sourceKeys() {
        return new TreeSet<>(sources.keySet());
    }

    public static Item itemOf(String id) {
        Identifier parsed = Identifier.tryParse(id);
        return parsed == null ? Items.AIR : Registries.ITEM.get(parsed);
    }
}
