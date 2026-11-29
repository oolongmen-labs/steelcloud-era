package com.steelcloud.society.impl;

import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.core.api.currency.CurrencyService;
import com.steelcloud.core.api.market.SalePolicyService;
import com.steelcloud.society.SocietyIds;
import com.steelcloud.society.SteelCloudSociety;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * 禁售策略。默认名单来自 data/steelcloud-society/sale_policy.json，
 * 代码只负责加载与匹配，其它模组可改数据文件或注册更高优先级规则覆盖。
 */
public class SalePolicyServiceImpl implements SalePolicyService {
    private static final String DEFAULT_RESOURCE = "/data/steelcloud-society/sale_policy.json";

    private record Rule(Identifier key, int priority, boolean veto, Predicate<ItemStack> test) {}

    private final Map<Identifier, Rule> rules = new LinkedHashMap<>();
    private final List<String> vetoList = new ArrayList<>();
    private final List<String> allowList = new ArrayList<>();
    private final List<String> vetoKeywords = new ArrayList<>();
    private boolean loaded;

    public void loadDefaults() {
        if (loaded) {
            return;
        }
        loaded = true;
        try (var in = SalePolicyServiceImpl.class.getResourceAsStream(DEFAULT_RESOURCE)) {
            if (in == null) {
                SteelCloudSociety.logWarn("缺少 " + DEFAULT_RESOURCE + "，禁售名单为空");
            } else {
                JsonObject json = JsonParser.parseReader(
                        new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                readList(json, "veto_items", vetoList);
                readList(json, "allow_items", allowList);
                readList(json, "veto_keywords", vetoKeywords);
            }
        } catch (Exception e) {
            SteelCloudSociety.logWarn("读取禁售名单失败：" + e);
        }

        registerRule(new Identifier(SocietyIds.MOD_ID, "currency"), 200, true, SalePolicyServiceImpl::isCurrencyItem);
        registerRule(new Identifier(SocietyIds.MOD_ID, "wallet"), 200, true,
                stack -> Registries.ITEM.getId(stack.getItem()).getPath().endsWith("wallet"));
        registerRule(new Identifier(SocietyIds.MOD_ID, "enchanted"), 180, true,
                stack -> stack.hasEnchantments() || stack.isOf(Items.ENCHANTED_BOOK));
        registerRule(new Identifier(SocietyIds.MOD_ID, "default_list"), 150, true,
                stack -> vetoList.contains(Registries.ITEM.getId(stack.getItem()).toString()));
        registerRule(new Identifier(SocietyIds.MOD_ID, "keyword"), 150, true,
                stack -> vetoKeywords.stream().anyMatch(k -> Registries.ITEM.getId(stack.getItem()).getPath().contains(k)));
        registerRule(new Identifier(SocietyIds.MOD_ID, "allow_list"), 100, false,
                stack -> allowList.contains(Registries.ITEM.getId(stack.getItem()).toString()));
    }

    private static void readList(JsonObject json, String key, List<String> out) {
        JsonArray arr = json.getAsJsonArray(key);
        if (arr == null) {
            return;
        }
        arr.forEach(e -> out.add(e.getAsString()));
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

    @Override
    public void registerRule(Identifier key, int priority, boolean veto, Predicate<ItemStack> rule) {
        rules.put(key, new Rule(key, priority, veto, rule));
    }

    @Override
    public boolean unregisterRule(Identifier key) {
        return rules.remove(key) != null;
    }

    @Override
    public Verdict verdict(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return Verdict.VETO;
        }
        return rules.values().stream()
                .sorted(Comparator.comparingInt(Rule::priority).reversed())
                .filter(r -> r.test.test(stack))
                .findFirst()
                .map(r -> r.veto ? Verdict.VETO : Verdict.ALLOW)
                .orElse(Verdict.PASS);
    }

    public boolean isSellable(ItemStack stack) {
        return verdict(stack) != Verdict.VETO;
    }

    public List<String> vetoList() {
        return vetoList;
    }

    public static Item itemOf(String id) {
        return Registries.ITEM.get(new Identifier(id));
    }
}
