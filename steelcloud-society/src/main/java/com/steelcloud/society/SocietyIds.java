package com.steelcloud.society;

import net.minecraft.util.Identifier;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** 社会模块共享常量。 */
public final class SocietyIds {
    private SocietyIds() {}

    public static final String MOD_ID = "steelcloud-society";

    public static final Identifier CURRENCY = new Identifier("caihongcity", "chb");

    public static final UUID GOVERNMENT =
            UUID.nameUUIDFromBytes("steelcloud:society:government".getBytes(StandardCharsets.UTF_8));

    /** 政府账面账户：与 {@link #GOVERNMENT} 是同一个 UUID，只是名字更适合读。 */
    public static final UUID GOVERNMENT_ACCOUNT = GOVERNMENT;

    /** 内置测试企业的固定 UUID（跨存档稳定，便于命令里直接引用）。 */
    public static final UUID TEST_COMPANY =
            UUID.nameUUIDFromBytes("steelcloud:society:test-company".getBytes(StandardCharsets.UTF_8));

    /** 内置测试企业名称。 */
    public static final String TEST_COMPANY_NAME = "TEST";

    /** 政府账户的初始账面资金。 */
    public static final long GOVERNMENT_INITIAL_BALANCE = 1000L;

    /** 内置测试企业的初始账面资产。 */
    public static final long TEST_COMPANY_INITIAL_ASSETS = 1000L;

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
