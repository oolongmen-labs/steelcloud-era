package com.steelcloud.society;

import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.core.api.market.ItemKnowledgeService;
import com.steelcloud.core.api.market.MarketPriceService;
import com.steelcloud.core.api.market.SalePolicyService;
import com.steelcloud.core.api.society.CompanyService;
import com.steelcloud.core.api.society.SalespersonService;
import com.steelcloud.core.api.society.VirtualAccountService;
import com.steelcloud.society.content.SocietyContent;
import com.steelcloud.society.impl.ClerkSchedule;
import com.steelcloud.society.impl.CompanyServiceImpl;
import com.steelcloud.society.impl.FirstJoinGrant;
import com.steelcloud.society.impl.ItemKnowledgeServiceImpl;
import com.steelcloud.society.impl.KnowledgeSampler;
import com.steelcloud.society.impl.MarketPriceServiceImpl;
import com.steelcloud.society.impl.SalePolicyServiceImpl;
import com.steelcloud.society.impl.SalespersonServiceImpl;
import com.steelcloud.society.impl.SocietyCommand;
import com.steelcloud.society.impl.SocietyRuntime;
import com.steelcloud.society.impl.VirtualAccountServiceImpl;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 钢云纪元：社会 入口。 */
public class SteelCloudSociety implements ModInitializer {
    public static final String MOD_ID = "steelcloud-society";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        CompanyServiceImpl companies = new CompanyServiceImpl();
        SteelCloudServices.register(CompanyService.class, companies);
        SteelCloudServices.register(VirtualAccountService.class, new VirtualAccountServiceImpl());
        SteelCloudServices.register(SalespersonService.class, new SalespersonServiceImpl());
        SteelCloudServices.register(ItemKnowledgeService.class, new ItemKnowledgeServiceImpl());
        SteelCloudServices.register(MarketPriceService.class, new MarketPriceServiceImpl());
        SteelCloudServices.register(SalePolicyService.class, new SalePolicyServiceImpl());

        SocietyContent.register();
        SocietyCommand.register();
        ClerkSchedule.register();
        FirstJoinGrant.register();
        KnowledgeSampler.register();

        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            SocietyRuntime.setServer(server);
            companies.attach(server.getOverworld());
            ((SalePolicyServiceImpl) SteelCloudServices.get(SalePolicyService.class)).loadDefaults();
            logInfo("society ready (companies="
                    + SteelCloudServices.get(CompanyService.class).getAll().size() + ")");
        });

        logInfo("steelcloud-society initialized");
    }

    public static void logInfo(String message) {
        LOGGER.info(message);
    }

    public static void logWarn(String message) {
        LOGGER.warn(message);
    }
}
