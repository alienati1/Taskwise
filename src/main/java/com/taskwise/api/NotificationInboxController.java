package com.taskwise.api;

import com.taskwise.domain.NotifyRecord;
import com.taskwise.security.OperatorContext;
import com.taskwise.service.notify.NotifyInboxService;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Current user's in-app notifications. Users can only see and mark their own records. */
@RestController
@RequestMapping("/api/notifications")
public class NotificationInboxController {

    public record NotificationResponse(Long notifyRecordId, String notifyRecordSubject, String notifyRecordBody,
            String notifyObjectType, Long notifyObjectId, String notifyEventType, String notifyRecordStatus,
            LocalDateTime createdTime, LocalDateTime notifyRecordReadTime) {
        static NotificationResponse of(NotifyRecord r) {
            return new NotificationResponse(r.getNotifyRecordId(), r.getNotifyRecordSubject(),
                    r.getNotifyRecordBody(), r.getNotifyObjectType(), r.getNotifyObjectId(),
                    r.getNotifyEventType(), r.getNotifyRecordStatus(), r.getCreatedTime(),
                    r.getNotifyRecordReadTime());
        }
    }

    public record NotificationPage(List<NotificationResponse> items, long total, int page, int size) {
    }

    private final NotifyInboxService service;

    public NotificationInboxController(NotifyInboxService service) {
        this.service = service;
    }

    @GetMapping
    public NotificationPage list(@RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        Page<NotifyRecord> result = service.list(OperatorContext.current().userId(), unreadOnly, page, size);
        return new NotificationPage(result.getContent().stream().map(NotificationResponse::of).toList(),
                result.getTotalElements(), result.getNumber(), result.getSize());
    }

    @PostMapping("/{id}/read")
    public NotificationResponse markRead(@PathVariable("id") long id) {
        return NotificationResponse.of(service.markRead(OperatorContext.current().userId(), id));
    }
}
