package com.steelcloud.core.api;

/** NBT 字符串键常量。注意：这些是 NbtCompound 的键，不是 Identifier。 */
public final class NbtKeys {
    public static final String ORIGIN     = "steelcloud:origin";
    public static final String TRAIN_LINK = "steelcloud:train_link";
    public static final String HEALTH     = "steelcloud:health";
    public static final String SLOTS      = "steelcloud:slots";
    /**
     * 货币面额（int）。本模组的钢云铸币用这个键；键名刻意不带命名空间前缀，
     * 其它模组自发货币也照这个约定即可（不绑定任何具体模组的 id）。
     */
    public static final String DENOMINATION = "Denomination";

    private NbtKeys() {}
}
