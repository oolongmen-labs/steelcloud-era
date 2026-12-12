package com.steelcloud.core.impl;

import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.core.api.currency.CurrencyService;
import com.steelcloud.core.api.compat.ModCompatService;
import com.steelcloud.core.api.currency.PaymentService;
import com.steelcloud.core.api.trim.TrimService;
import com.steelcloud.core.impl.command.SteelCloudCommand;
import com.steelcloud.core.impl.compat.ConsoleLangCompat;
import com.steelcloud.core.impl.compat.ModCompatServiceImpl;
import com.steelcloud.core.impl.content.currency.RainbowCurrency;
import com.steelcloud.core.impl.content.materials.SteelCloudMaterials;
import com.steelcloud.core.impl.content.worldgen.SteelCloudWorldGen;
import com.steelcloud.core.impl.currency.CurrencyServiceImpl;
import com.steelcloud.core.impl.currency.PaymentServiceImpl;
import com.steelcloud.core.impl.trim.TrimEffects;
import com.steelcloud.core.impl.trim.TrimServiceImpl;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SteelCloudCore implements ModInitializer {
    public static final String MOD_ID = "steelcloud-core";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        // 汉化控制台（ServerLang）软兼容：把本组织各模块的语言表注册过去，未安装时什么也不做
        ConsoleLangCompat.register();

        // 注册核心自带的 currency 实现
        CurrencyServiceImpl currencyService = new CurrencyServiceImpl();
        SteelCloudServices.register(CurrencyService.class, currencyService);
        SteelCloudServices.register(PaymentService.class, new PaymentServiceImpl(currencyService));
        // 柜台交易引擎：任何模块实现 TradeCounter 即可复用整套买卖与找零
        SteelCloudServices.register(com.steelcloud.core.api.trade.TradeService.class,
                new com.steelcloud.core.impl.trade.TradeServiceImpl());
        // 政府物价表：只读，来自 data/steelcloud/prices.json（政府定价不随成交变化）
        com.steelcloud.core.impl.economy.PriceTableServiceImpl priceTable =
                new com.steelcloud.core.impl.economy.PriceTableServiceImpl();
        SteelCloudServices.register(com.steelcloud.core.api.economy.PriceTableService.class, priceTable);
        SteelCloudServices.register(com.steelcloud.core.api.economy.PriceTableExtension.class, priceTable);

        // 纹饰：材料查询服务 + 4 种功能纹饰的结算
        SteelCloudServices.register(ModCompatService.class, new ModCompatServiceImpl());
        SteelCloudServices.register(TrimService.class, new TrimServiceImpl());
        TrimEffects.register();

        SteelCloudMaterials.register();
        RainbowCurrency.register();
        SteelCloudWorldGen.register();
        SteelCloudCommand.register();
        String version = FabricLoader.getInstance().getModContainer(MOD_ID)
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElse("unknown");
        LOGGER.info("SteelCloud Core initialized (version={})", version);
    }
}
