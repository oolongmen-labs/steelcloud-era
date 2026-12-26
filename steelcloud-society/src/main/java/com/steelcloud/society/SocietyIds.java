package com.steelcloud.society;

import com.steelcloud.core.api.currency.CurrencyIds;
import net.minecraft.util.Identifier;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** 社会模块共享常量。 */
public final class SocietyIds {
    private SocietyIds() {}

    public static final String MOD_ID = "steelcloud-society";

    /** 本模组货币：直接引用核心的 {@link CurrencyIds#COIN}，避免各处写字面量。 */
    public static final Identifier CURRENCY = CurrencyIds.COIN;

    public static final UUID GOVERNMENT =
            UUID.nameUUIDFromBytes("steelcloud:society:government".getBytes(StandardCharsets.UTF_8));

    /** 政府账面账户：与 {@link #GOVERNMENT} 是同一个 UUID，只是名字更适合读。 */
    public static final UUID GOVERNMENT_ACCOUNT = GOVERNMENT;

    /** 政府账户的初始账面资金。 */
    public static final long GOVERNMENT_INITIAL_BALANCE = 2500L;

    public static final String DEPT_TREASURY = "treasury";
    public static final String DEPT_COMPANY = "company";

    public static final String NBT_DEPARTMENT = "Department";
    public static final String NBT_COMPANY = "Company";
    public static final String NBT_WORKSTATION = "Workstation";
    public static final String NBT_COUNTER = "Counter";
    public static final String NBT_STOCK = "Stock";
    public static final String NBT_CASH = "Cash";
    public static final String NBT_RESTOCK_DAY = "RestockDay";
    public static final String NBT_PHASE = "Phase";
    public static final String NBT_RESTOCK_END = "RestockEnd";

    public static final String NBT_POS = "Pos";
    public static final String NBT_BLOCK = "Block";
    public static final String NBT_STATE = "State";
}
