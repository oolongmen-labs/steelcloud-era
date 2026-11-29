package com.steelcloud.core.api;

/** NBT 字符串键常量。注意：这些是 NbtCompound 的键，不是 Identifier。 */
public final class NbtKeys {
    public static final String ORIGIN     = "steelcloud:origin";
    public static final String TRAIN_LINK = "steelcloud:train_link";
    public static final String HEALTH     = "steelcloud:health";
    public static final String SLOTS      = "steelcloud:slots";
    /**
     * 货币面额（int）。刻意不带命名空间前缀，且与彩虹市 caihongcity-currency
     * 使用同一个键：两个模组的彩虹币是同一个物品 id，面额语义必须能互相读懂。
     */
    public static final String DENOMINATION = "Denomination";

    private NbtKeys() {}
}
