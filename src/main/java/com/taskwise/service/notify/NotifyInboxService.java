package com.taskwise.service.notify;

import com.taskwise.common.exception.ReferentialIntegrityException;
import com.taskwise.domain.NotifyRecord;
import com.taskwise.repo.NotifyRecordRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** In-app notification inbox of the current user: listing and marking as read (requirement 26.9). */
@Service
public class NotifyInboxService {

    private static final int MAX_PAGE_SIZE = 100;

    private final NotifyRecordRepository repository;
    private final Clock clock;

    public NotifyInboxService(NotifyRecordRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<NotifyRecord> list(long userId, boolean unreadOnly, int page, int size) {
        PageRequest pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), MAX_PAGE_SIZE));
        return unreadOnly
                ? repository.findByUserIdAndNotifyChannelTypeAndNotifyRecordReadTimeIsNullOrderByNotifyRecordIdDesc(
                        userId, NotifyRecord.CHANNEL_IN_APP, pageable)
                : repository.findByUserIdAndNotifyChannelTypeOrderByNotifyRecordIdDesc(userId,
                        NotifyRecord.CHANNEL_IN_APP, pageable);
    }

    /** Marks the notification read. Repeating the call keeps the first read time. */
    @Transactional
    public NotifyRecord markRead(long userId, long recordId) {
        NotifyRecord record = repository
                .findByNotifyRecordIdAndUserIdAndNotifyChannelType(recordId, userId, NotifyRecord.CHANNEL_IN_APP)
                .orElseThrow(() -> new ReferentialIntegrityException("notification not found", "notifyRecordId"));
        if (record.markRead(LocalDateTime.now(clock))) {
            return repository.save(record);
        }
        return record;
    }
}
