package com.steelcloud.society.impl;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.ArrayList;
import java.util.List;

/** 服务端运行时引用。 */
public final class SocietyRuntime {
    private static MinecraftServer server;

    private SocietyRuntime() {}

    public static void setServer(MinecraftServer value) {
        server = value;
    }

    public static MinecraftServer server() {
        if (server == null) {
            throw new IllegalStateException("社会模块尚未拿到服务器实例");
        }
        return server;
    }

    public static SocietyLedger ledger() {
        return SocietyLedger.get(server().getOverworld());
    }

    public static List<ServerPlayerEntity> players() {
        return new ArrayList<>(server().getPlayerManager().getPlayerList());
    }
}
