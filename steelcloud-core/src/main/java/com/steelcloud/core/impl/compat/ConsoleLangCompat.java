package com.steelcloud.core.impl.compat;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.steelcloud.core.impl.SteelCloudCore;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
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
 * <p><b>2026-12-13 重做</b>：ServerLang 0.2 把 Java 包名从 {@code io.github.railwayloverlm.serverlang}
 * 迁到 {@code com.lamian.serverlang}，并改成 Architectury 双平台构建；模组 id 仍是 {@code serverlang}，
 * 配置路径与资源路径未变。本桥不写编译期依赖、纯反射调用，因此只需换入口类名——旧包名仍留在候选列表里，
 * 装 0.1 时代的老版本也能接上。注册成功后还会用新 API 的 {@code translate(key, args...)} 反查一条示例键，
 * 让「装上了但没生效」这类问题在 {@code /steelcloud compat} 里直接暴露。
 *
 * <p>注册时机与 ServerLang 自己的 {@code LanguageStore.reload()} 无关：API 注册写进独立的
 * {@code registered} 层，先注册后重载也不会被清掉。
 *
 * <p>没装 ServerLang 时这里什么也不做，模组行为与之前完全一致（不构成硬前置）。
 *
 * <p>{@code assets/minecraft/lang} 里的原版键<b>不注册</b>：那批是我们覆写原版名称用的，注册进去会把
 * 控制台里的原版文案也顶掉，超出“兼容”的范围。
 */
public final class ConsoleLangCompat {
    /** 提供 {@code ServerLangApi} 的模组 id（Architectury 改建后未变）。 */
    private static final String SERVERLANG = "serverlang";

    /** 候选 API 入口类：新包名优先，旧包名兜底。 */
    private static final List<String> API_CLASSES = List.of(
            "com.lamian.serverlang.api.ServerLangApi",
            "io.github.railwayloverlm.serverlang.api.ServerLangApi");

    /** 要登记的命名空间（与各模块的 assets 目录名一致；核心模块的物品在 {@code steelcloud} 下）。 */
    private static final List<String> NAMESPACES = List.of(
            "steelcloud", "steelcloud-survival", "steelcloud-industry",
            "steelcloud-society", "steelcloud-transport");

    /** 我们自带语言文件的语种。 */
    private static final List<String> LANGUAGES = List.of("en_us", "zh_cn");

    /** 自检用的键：注册完反查一次，能翻成中文说明整条链路真的通了。 */
    private static final String SAMPLE_KEY = "item.steelcloud.wallet";

    private static final Gson GSON = new Gson();
    private static final TypeToken<LinkedHashMap<String, String>> MAP_TYPE =
            new TypeToken<LinkedHashMap<String, String>>() {};

    private static boolean attempted;
    private static boolean available;
    private static int keyCount;
    private static String apiClass;
    private static String apiVersion;
    private static String sample;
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
            Class<?> api = null;
            Method registerAll = null;
            for (String name : API_CLASSES) {
                try {
                    Class<?> candidate = Class.forName(name, true, ConsoleLangCompat.class.getClassLoader());
                    registerAll = candidate.getMethod("registerAll", String.class, Map.class);
                    api = candidate;
                    break;
                } catch (ClassNotFoundException | NoSuchMethodException ignored) {
                    // 换下一个候选
                }
            }
            if (api == null) {
                throw new IllegalStateException("找不到可用的 ServerLangApi，试过 " + API_CLASSES);
            }
            apiClass = api.getName();
            apiVersion = readVersion(api);

            int total = 0;
            for (String language : LANGUAGES) {
                Map<String, String> entries = collect(language);
                if (entries.isEmpty()) {
                    continue;
                }
                // 静态方法；写进 registered 层，优先级最高且 /serverlang reload 不会清掉
                registerAll.invoke(null, language, entries);
                total += entries.size();
            }
            keyCount = total;
            available = true;
            sample = selfCheck(api);

            SteelCloudCore.LOGGER.info(
                    "ServerLang bridge: {} (API {}), registered {} Steelcloud entries for {}; self-check: {}",
                    apiClass, apiVersion == null ? "?" : apiVersion, total, LANGUAGES, sample);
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

    /** 接上的入口类全名，未接上时为 {@code null}。 */
    public static String apiClass() {
        return apiClass;
    }

    /** ServerLang 声明的 API 版本（{@code API_VERSION} 字段），取不到时为 {@code null}。 */
    public static String apiVersion() {
        return apiVersion;
    }

    /** 自检结果：示例键渲染成的文字，或失败原因。 */
    public static String sample() {
        return sample;
    }

    /** 桥接失败原因，成功或未安装时为 {@code null}。 */
    public static String failure() {
        return failure;
    }

    /** 供 {@code /steelcloud compat} 打印的摘要（多行）。 */
    public static List<String> describe() {
        List<String> lines = new ArrayList<>();
        if (!FabricLoader.getInstance().isModLoaded(SERVERLANG)) {
            lines.add("serverlang 未安装：控制台按原版行为输出（不影响玩法）");
            return lines;
        }
        if (failure != null) {
            lines.add("serverlang 已安装，但桥接失败：" + failure);
            lines.add("  控制台保持英文，本模组玩法不受影响");
            return lines;
        }
        if (!attempted) {
            lines.add("serverlang 已安装，尚未初始化");
            return lines;
        }
        lines.add("serverlang 已安装：" + apiClass + (apiVersion == null ? "" : "（API " + apiVersion + "）"));
        lines.add("已注册 " + keyCount + " 条钢云文案（" + String.join("/", LANGUAGES)
                + "），控制台消息跟随控制台语言；/serverlang reload 不会清掉这些条目");
        lines.add("自检 " + SAMPLE_KEY + " → " + sample);
        return lines;
    }

    /** 用新 API 的 {@code translate(key, args...)} 反查示例键；老 API 没有这个方法就跳过。 */
    private static String selfCheck(Class<?> api) {
        try {
            Method translate = api.getMethod("translate", String.class, Object[].class);
            Object rendered = translate.invoke(null, SAMPLE_KEY, new Object[] {new Object[0]});
            if (rendered == null) {
                return "未命中（API 返回 null，检查语言文件是否真的注册进去）";
            }
            String text = rendered.toString();
            return text.equals(SAMPLE_KEY) ? "未命中（返回了原始键，缺这条翻译）" : text;
        } catch (NoSuchMethodException e) {
            return "跳过（该版本没有 translate(key, args...)）";
        } catch (Throwable t) {
            return "调用失败（" + t.getClass().getSimpleName() + ": " + t.getMessage() + "）";
        }
    }

    private static String readVersion(Class<?> api) {
        try {
            Field field = api.getField("API_VERSION");
            Object value = field.get(null);
            return value == null ? null : value.toString();
        } catch (Throwable ignored) {
            return null;
        }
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
