package com.steelcloud.society;

import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.core.api.economy.EconomyService;
import com.steelcloud.core.api.market.ItemKnowledgeService;
import com.steelcloud.core.api.market.MarketPriceService;
import com.steelcloud.core.api.market.SalePolicyService;
import com.steelcloud.core.api.society.CompanyService;
import com.steelcloud.core.api.society.SalespersonService;
import com.steelcloud.core.api.society.VirtualAccountService;
import com.steelcloud.society.content.SocietyContent;
import com.steelcloud.society.impl.ClerkSchedule;
import com.steelcloud.society.impl.DebugFlags;
import com.steelcloud.society.impl.CompanyServiceImpl;
import com.steelcloud.society.impl.FirstJoinGrant;
import com.steelcloud.society.impl.ItemKnowledgeServiceImpl;
import com.steelcloud.society.impl.ItemOwnershipServiceImpl;
import com.steelcloud.society.impl.TreasuryIncome;
import com.steelcloud.society.impl.UnlockScheduler;
import com.steelcloud.society.impl.KnowledgeSampler;
import com.steelcloud.society.impl.MarketPriceServiceImpl;
import com.steelcloud.society.impl.SalePolicyServiceImpl;
import com.steelcloud.society.impl.SalespersonServiceImpl;
import com.steelcloud.society.impl.SocietyBootstrap;
import com.steelcloud.society.impl.SocietyCommand;
import com.steelcloud.society.impl.SocietyRuntime;
import com.steelcloud.society.impl.VirtualAccountServiceImpl;
import com.steelcloud.society.impl.economy.EconomyLedgerService;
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
        SteelCloudServices.register(EconomyService.class, new EconomyLedgerService());
        CompanyServiceImpl companies = new CompanyServiceImpl();
        SteelCloudServices.register(CompanyService.class, companies);
        SteelCloudServices.register(VirtualAccountService.class, new VirtualAccountServiceImpl());
        SteelCloudServices.register(SalespersonService.class, new SalespersonServiceImpl());
        SteelCloudServices.register(ItemKnowledgeService.class, new ItemKnowledgeServiceImpl());
        SteelCloudServices.register(com.steelcloud.core.api.market.ItemOwnershipService.class,
                new ItemOwnershipServiceImpl());
        SteelCloudServices.register(com.steelcloud.core.api.trade.TradeQuotaService.class,
                new com.steelcloud.society.impl.TradeQuotaServiceImpl());
        SteelCloudServices.register(MarketPriceService.class, new MarketPriceServiceImpl());
        SalePolicyServiceImpl policy = new SalePolicyServiceImpl();
        SteelCloudServices.register(SalePolicyService.class, policy);

        policy.init();
        SocietyContent.register();
        SocietyCommand.register();
        com.steelcloud.society.net.SocietyServerNet.register();
        ClerkSchedule.register();
        FirstJoinGrant.register();
        KnowledgeSampler.register();
        UnlockScheduler.register();
        TreasuryIncome.register();

        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            SocietyRuntime.setServer(server);
            DebugFlags.syncFromConfig();
            companies.attach(server.getOverworld());
            SocietyBootstrap.ensure(server);
            policy.reload();
            logInfo("society ready (companies="
                    + SteelCloudServices.get(CompanyService.class).getAll().size() + ")");
        });

        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            // 换服/重进时不要沿用上一个 server 的账本实例
            com.steelcloud.society.impl.SocietyLedger.invalidateCache();
        });

        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.JOIN.register(
                (handler, sender, server) -> {
                    if (DebugFlags.isHighlighted(handler.getPlayer().getUuid())) {
                        com.steelcloud.society.net.SocietyNet.sendHighlight(handler.getPlayer(), true);
                    }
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
