package com.steelcloud.society.impl;

import com.steelcloud.core.api.persistence.SteelCloudPersistentState;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.Identifier;

/**
 * 社会模块的一个“存档域”：一份独立的 {@code .dat}。
 *
 * <p>拆域的目的不是省性能（数据量很小），而是**损坏隔离与可审计**：
 * 企业档案被写坏时，账户余额与成交历史还在；反之亦然。每个域各自 {@code markDirty}，
 * 原版持久化只重写被标脏的那几份。
 */
public final class SocietyDomainState extends SteelCloudPersistentState {
    private final String name;
    private final NbtCompound root;

    SocietyDomainState(String name, NbtCompound root) {
        this.name = name;
        this.root = root;
    }

    public String name() {
        return name;
    }

    public NbtCompound root() {
        return root;
    }

    @Override
    public Identifier getId() {
        return new Identifier("steelcloud-society", name);
    }

    @Override
    public NbtCompound writeNbt(NbtCompound nbt) {
        nbt.copyFrom(root);
        return nbt;
    }
}
