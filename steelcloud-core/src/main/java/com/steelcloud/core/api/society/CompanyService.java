package com.steelcloud.core.api.society;

import net.minecraft.item.Item;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;

/** 公司档案与资产；一个玩家可拥有多个公司，名称全局唯一（忽略大小写）。 */
public interface CompanyService {
    UUID create(UUID owner, String name, String description, long initialAssets);

    Optional<CompanyRecord> get(UUID companyId);

    Collection<CompanyRecord> getAll();

    List<CompanyRecord> getByOwner(UUID owner);

    boolean isOwner(UUID companyId, UUID player);

    boolean nameTaken(String name);

    long assets(UUID companyId);

    boolean depositAssets(UUID companyId, long amount);

    boolean withdrawAssets(UUID companyId, long amount);

    int stockOf(UUID companyId, Item item);

    boolean addStock(UUID companyId, Item item, int count);

    boolean removeStock(UUID companyId, Item item, int count);

    OptionalLong priceOf(UUID companyId, Item item);

    void setPrice(UUID companyId, Item item, long price);

    CompanyWallet walletOf(UUID companyId);
}
