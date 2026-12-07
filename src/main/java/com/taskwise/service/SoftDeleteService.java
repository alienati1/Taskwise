package com.taskwise.service;

import com.taskwise.domain.Attachment;
import com.taskwise.domain.DomainObjectType;
import com.taskwise.domain.Note;
import com.taskwise.repo.AttachmentRepository;
import com.taskwise.repo.NoteRepository;
import com.taskwise.repo.ObjectTagRepository;
import com.taskwise.repo.RaciRepository;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 逻辑删除与多态关联级联软删除(需求 1.4、1.5、1.7、1.9)。
 *
 * <p>删除对象时,在同一事务内按对象类型把 RACI、Note、Object_Tag、Attachment 中指向该对象的
 * 记录全部置 DELETED_FLAG=true;Note 上的附件随 Note 一并处理。任一步骤抛出运行时异常,
 * 整个事务(含对象自身的删除)回滚,所有记录的删除标记保持原值。
 *
 * <p>已删除记录不占用唯一键:所有唯一约束都是 {@code WHERE DELETED_FLAG = false} 的部分唯一索引
 * (见 V2/V3 迁移),因此软删除后同样的键可以重新创建。
 */
@Service
public class SoftDeleteService {

    private final RaciRepository raciRepository;
    private final NoteRepository noteRepository;
    private final ObjectTagRepository objectTagRepository;
    private final AttachmentRepository attachmentRepository;

    public SoftDeleteService(RaciRepository raciRepository,
                             NoteRepository noteRepository,
                             ObjectTagRepository objectTagRepository,
                             AttachmentRepository attachmentRepository) {
        this.raciRepository = raciRepository;
        this.noteRepository = noteRepository;
        this.objectTagRepository = objectTagRepository;
        this.attachmentRepository = attachmentRepository;
    }

    /**
     * 在同一事务内先执行对象自身的软删除,再级联软删除其多态关联。
     *
     * @param ownerDelete 将对象自身置删除标记的动作(通常为对应仓库的 softDelete)
     */
    @Transactional
    public void softDelete(DomainObjectType type, Long objectId, Runnable ownerDelete) {
        Objects.requireNonNull(ownerDelete, "ownerDelete");
        ownerDelete.run();
        cascadeSoftDelete(type, objectId);
    }

    /** 仅级联软删除指向 (type, objectId) 的多态关联记录;加入调用方已有的事务。 */
    @Transactional
    public void cascadeSoftDelete(DomainObjectType type, Long objectId) {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(objectId, "objectId");
        String typeCode = type.name();

        if (type.supportsRaci()) {
            raciRepository.findByObjectTypeAndObjectId(typeCode, objectId)
                    .forEach(raciRepository::softDelete);
        }
        if (type.supportsObjectTag()) {
            objectTagRepository.findByObjectTypeAndObjectId(typeCode, objectId)
                    .forEach(objectTagRepository::softDelete);
        }
        if (type.supportsNote()) {
            List<Note> notes = noteRepository.findByRelatedObjectTypeAndRelatedObjectId(typeCode, objectId);
            for (Note note : notes) {
                softDeleteAttachments(DomainObjectType.NOTE, note.getId());
                noteRepository.softDelete(note);
            }
        }
        if (type.supportsAttachment()) {
            softDeleteAttachments(type, objectId);
        }

        // 立即刷新,使约束或乐观锁失败在本方法内抛出并触发整体回滚。
        raciRepository.flush();
    }

    private void softDeleteAttachments(DomainObjectType type, Long objectId) {
        List<Attachment> attachments = attachmentRepository.findByObjectTypeAndObjectId(type.name(), objectId);
        attachments.forEach(attachmentRepository::softDelete);
    }
}
