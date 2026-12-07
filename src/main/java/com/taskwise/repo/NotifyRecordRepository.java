package com.taskwise.repo;

import com.taskwise.domain.NotifyRecord;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface NotifyRecordRepository extends BaseRepository<NotifyRecord, Long> {

    Page<NotifyRecord> findByUserIdAndNotifyChannelTypeOrderByNotifyRecordIdDesc(Long userId,
            String notifyChannelType, Pageable pageable);

    Page<NotifyRecord> findByUserIdAndNotifyChannelTypeAndNotifyRecordReadTimeIsNullOrderByNotifyRecordIdDesc(
            Long userId, String notifyChannelType, Pageable pageable);

    Optional<NotifyRecord> findByNotifyRecordIdAndUserIdAndNotifyChannelType(Long notifyRecordId, Long userId,
            String notifyChannelType);
}
