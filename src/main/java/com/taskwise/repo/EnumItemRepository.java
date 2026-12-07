package com.taskwise.repo;

import com.taskwise.domain.EnumItem;
import java.util.List;
import java.util.Optional;

public interface EnumItemRepository extends BaseRepository<EnumItem, Long> {

    Optional<EnumItem> findByProjectIdAndEnumItemFieldAndEnumItemCode(Long projectId, String field, String code);

    /** 按 ENUM_ITEM_SORT_NO 升序(数值越小优先级越高),同序号按主键保证稳定。 */
    List<EnumItem> findByProjectIdAndEnumItemFieldOrderByEnumItemSortNoAscEnumItemIdAsc(Long projectId,
            String field);

    long countByProjectIdAndEnumItemFieldAndEnumItemEnabledFlagTrue(Long projectId, String field);

    boolean existsByProjectIdAndEnumItemFieldAndEnumItemCodeAndEnumItemEnabledFlagTrue(Long projectId,
            String field, String code);
}
