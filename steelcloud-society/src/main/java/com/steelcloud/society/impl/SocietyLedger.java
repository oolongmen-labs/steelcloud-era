package com.steelcloud.society.impl;

import com.steelcloud.core.api.persistence.SteelCloudPersistentState;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;

/** 社会模块统一存档：公司档案、探索知识、成交历史、虚拟账户。 */
public class SocietyLedger extends SteelCloudPersistentState {
    private static final String ID = "steelcloud_society";

    private final NbtCompound root;

    public SocietyLedger() {
        this(new NbtCompound());
    }

    private SocietyLedger(NbtCompound root) {
        this.root = root;
    }

    public static SocietyLedger get(ServerWorld world) {
        return world.getServer().getOverworld().getPersistentStateManager()
                .getOrCreate(SocietyLedger::fromNbt, SocietyLedger::new, ID);
    }

    private static SocietyLedger fromNbt(NbtCompound nbt) {
        return new SocietyLedger(nbt);
    }

    public NbtCompound root() {
        return root;
    }

    public NbtCompound companies() {
        if (!root.contains("Companies")) {
            root.put("Companies", new NbtCompound());
        }
        return root.getCompound("Companies");
    }

    public NbtCompound company(String id) {
        NbtCompound all = companies();
        if (!all.contains(id)) {
            all.put(id, new NbtCompound());
        }
        return all.getCompound(id);
    }

    public NbtCompound virtualAccounts() {
        if (!root.contains("VAccounts")) {
            root.put("VAccounts", new NbtCompound());
        }
        return root.getCompound("VAccounts");
    }

    public NbtCompound trades() {
        if (!root.contains("Trades")) {
            root.put("Trades", new NbtCompound());
        }
        return root.getCompound("Trades");
    }

    public NbtCompound known() {
        if (!root.contains("Known")) {
            root.put("Known", new NbtCompound());
        }
        return root.getCompound("Known");
    }

    public void markKnown(Identifier itemId) {
        known().putBoolean(itemId.toString(), true);
        markDirty();
    }

    public boolean isKnown(Identifier itemId) {
        return known().getBoolean(itemId.toString());
    }

    @Override
    public Identifier getId() {
        return new Identifier("steelcloud-society", "ledger");
    }

    @Override
    public NbtCompound writeNbt(NbtCompound nbt) {
        nbt.copyFrom(root);
        return nbt;
    }
}
