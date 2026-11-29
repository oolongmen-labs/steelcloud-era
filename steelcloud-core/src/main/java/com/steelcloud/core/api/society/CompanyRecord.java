package com.steelcloud.core.api.society;

import java.util.UUID;

/** 公司档案快照；assets 为账面数字，实体现钞另行持有。 */
public record CompanyRecord(UUID id, String name, String description, UUID owner, long createdAt, long assets) {
}
