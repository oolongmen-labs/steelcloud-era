package com.steelcloud.core.impl.compat;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.steelcloud.core.impl.SteelCloudCore;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;

/**
 * 与 ServerLang（汉化控制台模组）的软兼容桥。
 *
 * <p>ServerLang 只认它自己内置的语言包、{@code config/serverlang/lang/*.json}，以及其它模组通过
 * {@code ServerLangApi} 注册的条目——它<b>不会</b>自动读取其它模组 jar 里的
 * {@code assets/<ns>/lang/*.json}。所以本模组的可翻译文案要在控制台里显示成中文，必须把键值主动注册过去。
 *
 * <p>做法：启动时若装了 ServerLang，就把本组织五个模块自带的中英语言文件整表注册进它的
 * {@code registered} 层（该层优先级最高，且 {@code /serverlang reload} 不会清掉）。这样所有已经写成
 * {@link net.minecraft.text.Text#translatable} 的文案（玩法提示、工业调试命令、物品名等）在控制台
 * 都会按控制台语言渲染，调用点一行都不用改。
 *
 * <p>没装 ServerLang 时这里什么也不做，模组行为与之前完全一致（不构成硬前置）。
 *
 * <p>{@code assets/minecraft/lang} 里的原版键<b>不注册</b>：那批是我们覆写原版名称用的，注册进去会把
 * 控制台里的原版文案也顶掉，超出“兼容”的范围。
 */
public final class ConsoleLangCompat {
    /** 提供 {@code ServerLangApi.registerAll(String, Map)} 的模组 id。 */
    private static final String SERVERLANG = "serverlang";
    private static final String API_CLASS = "io.github.railwayloverlm.serverlang.api.ServerLangApi";

    /** 要登记的命名空间（与各模块的 assets 目录名一致；核心模块的物品在 {@code steelcloud} 下）。 */
    private static final List<String> NAMESPACES = List.of(
            "steelcloud", "steelcloud-survival", "steelcloud-industry",
            "steelcloud-society", "steelcloud-transport");

    /** 我们自带语言文件的语种。 */
    private static final List<String> LANGUAGES = List.of("en_us", "zh_cn");

    private static final Gson GSON = new Gson();
    private static final TypeToken<LinkedHashMap<String, String>> MAP_TYPE =
            new TypeToken<LinkedHashMap<String, String>>() {};

    private static boolean attempted;
    private static boolean available;
    private static int keyCount;
    private static String failure;

    private ConsoleLangCompat() {}

    /** 幂等；由核心的 {@link SteelCloudCore#onInitialize()} 调用一次。 */
    public static synchronized void register() {
        if (attempted) {
            return;
        }
        attempted = true;

        if (!FabricLoader.getInstance().isModLoaded(SERVERLANG)) {
            return;
        }
        try {
            Method registerAll = Class.forName(API_CLASS, true, ConsoleLangCompat.class.getClassLoader())
                    .getMethod("registerAll", String.class, Map.class);
            available = true;
            int total = 0;
            for (String language : LANGUAGES) {
                Map<String, String> entries = collect(language);
                if (entries.isEmpty()) {
                    continue;
                }
                registerAll.invoke(null, language, entries);
                total += entries.size();
            }
            keyCount = total;
            SteelCloudCore.LOGGER.info(
                    "ServerLang present: registered {} Steelcloud translation entries for {} (console messages follow the console language)",
                    total, LANGUAGES);
        } catch (Throwable t) {
            // 软兼容：任何异常都只记录，绝不影响模组本体启动
            available = false;
            failure = t.getClass().getSimpleName() + ": " + t.getMessage();
            SteelCloudCore.LOGGER.warn("ServerLang bridge failed (console stays as-is): {}", failure);
        }
    }

    /** 是否成功接上了 ServerLang。 */
    public static boolean isAvailable() {
        return available;
    }

    /** 已注册的条目数（中英合计）。 */
    public static int registeredKeys() {
        return keyCount;
    }

    /** 桥接失败原因，成功或未安装时为 {@code null}。 */
    public static String failure() {
        return failure;
    }

    /** 供 {@code /steelcloud compat} 打印的一行摘要。 */
    public static String describe() {
        if (!FabricLoader.getInstance().isModLoaded(SERVERLANG)) {
            return "serverlang 未安装：控制台按原版行为输出（不影响玩法）";
        }
        if (failure != null) {
            return "serverlang 已安装，但桥接失败（" + failure + "）；控制台保持英文";
        }
        if (!attempted) {
            return "serverlang 已安装，尚未初始化";
        }
        return "serverlang 已安装：已注册 " + keyCount + " 条钢云文案（" + String.join("/", LANGUAGES)
                + "），控制台消息跟随控制台语言";
    }

    private static Map<String, String> collect(String language) {
        Map<String, String> merged = new LinkedHashMap<>();
        for (String namespace : NAMESPACES) {
            String path = "assets/" + namespace + "/lang/" + language + ".json";
            try (InputStream in = ConsoleLangCompat.class.getClassLoader().getResourceAsStream(path)) {
                if (in == null) {
                    continue;
                }
                Map<String, String> entries = GSON.fromJson(
                        new InputStreamReader(in, StandardCharsets.UTF_8), MAP_TYPE.getType());
                if (entries != null) {
                    merged.putAll(entries);
                }
            } catch (Exception e) {
                SteelCloudCore.LOGGER.warn("Failed to read {} for ServerLang bridge", path, e);
            }
        }
        return merged;
    }
}
