package com.steelcloud.core.impl.compat;

import com.steelcloud.core.api.compat.ModCompatService;
import com.steelcloud.core.impl.SteelCloudCore;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.SemanticVersion;
import net.fabricmc.loader.api.Version;

import java.util.Optional;

/** 模组兼容查询：基于 FabricLoader 的已加载模组列表。 */
public class ModCompatServiceImpl implements ModCompatService {
    @Override
    public boolean isLoaded(String modId) {
        return FabricLoader.getInstance().isModLoaded(modId);
    }

    @Override
    public Optional<String> getVersion(String modId) {
        return FabricLoader.getInstance().getModContainer(modId)
                .map(container -> container.getMetadata().getVersion().getFriendlyString());
    }

    @Override
    public boolean isVersionAtLeast(String modId, String minimum) {
        Optional<ModContainer> container = FabricLoader.getInstance().getModContainer(modId);
        if (container.isEmpty()) {
            return false;
        }
        Version version = container.get().getMetadata().getVersion();
        if (!(version instanceof SemanticVersion semantic)) {
            return false;
        }
        try {
            return semantic.compareTo(SemanticVersion.parse(minimum)) >= 0;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public boolean requireOrWarn(String modId, String minimumVersion, String featureName) {
        if (!isLoaded(modId)) {
            SteelCloudCore.LOGGER.warn("功能「{}」需要模组 {}（>= {}），当前未安装，已跳过",
                    featureName, modId, minimumVersion);
            return false;
        }
        if (minimumVersion != null && !isVersionAtLeast(modId, minimumVersion)) {
            SteelCloudCore.LOGGER.warn("功能「{}」需要模组 {} >= {}，当前版本 {}，已跳过",
                    featureName, modId, minimumVersion, getVersion(modId).orElse("unknown"));
            return false;
        }
        return true;
    }
}
