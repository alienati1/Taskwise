package com.taskwise.repo;

import com.taskwise.domain.StatusLog;
import java.util.List;

/** STATUS_LOG 只追加仓库:只有追加与查询,没有删除或修改入口。 */
public interface StatusLogRepository extends AppendOnlyRepository<StatusLog, Long> {

    List<StatusLog> findByObjectTypeAndObjectIdOrderByCreatedTimeAscIdAsc(String objectType, Long objectId);
}
