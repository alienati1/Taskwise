package com.taskwise.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;

import com.taskwise.domain.Attachment;
import com.taskwise.domain.BaseEntity;
import com.taskwise.domain.DomainObjectType;
import com.taskwise.domain.Note;
import com.taskwise.domain.ObjectTag;
import com.taskwise.domain.Raci;
import com.taskwise.repo.AttachmentRepository;
import com.taskwise.repo.NoteRepository;
import com.taskwise.repo.ObjectTagRepository;
import com.taskwise.repo.RaciRepository;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;
import org.mockito.Mockito;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

/**
 * 属性 3:对象删除级联软删除多态关联,且该过程是原子的。
 *
 * <p>仓库使用基于内存列表的 Mockito 桩(默认方法 {@code softDelete} 走真实实现),
 * 事务由真实的 Spring {@code @Transactional} 代理驱动,事务管理器在回滚时恢复所有记录的删除标记,
 * 以此验证 SoftDeleteService 的事务边界与异常传播。
 *
 * <p>**Validates: Requirements 1.7, 1.9**
 */
class SoftDeleteCascadePropertyTest {

    // ---------------------------------------------------------------- 内存存储

    private static final List<Raci> RACIS = new ArrayList<>();
    private static final List<ObjectTag> TAGS = new ArrayList<>();
    private static final List<Note> NOTES = new ArrayList<>();
    private static final List<Attachment> ATTACHMENTS = new ArrayList<>();
    private static final boolean[] OWNER_DELETED = new boolean[1];

    private static int stepCounter = 0;
    private static int failStep = 0; // 0 表示不注入失败

    private static long idSeq = 1_000_000L;

    private static final RaciRepository RACI_REPO = Mockito.mock(RaciRepository.class,
            Mockito.withSettings().defaultAnswer(Mockito.CALLS_REAL_METHODS));
    private static final NoteRepository NOTE_REPO = Mockito.mock(NoteRepository.class,
            Mockito.withSettings().defaultAnswer(Mockito.CALLS_REAL_METHODS));
    private static final ObjectTagRepository TAG_REPO = Mockito.mock(ObjectTagRepository.class,
            Mockito.withSettings().defaultAnswer(Mockito.CALLS_REAL_METHODS));
    private static final AttachmentRepository ATTACHMENT_REPO = Mockito.mock(AttachmentRepository.class,
            Mockito.withSettings().defaultAnswer(Mockito.CALLS_REAL_METHODS));

    private static final SoftDeleteService SERVICE;

    static {
        doAnswer(inv -> live(RACIS, inv.getArgument(0), inv.getArgument(1)))
                .when(RACI_REPO).findByObjectTypeAndObjectId(anyString(), anyLong());
        doAnswer(inv -> live(TAGS, inv.getArgument(0), inv.getArgument(1)))
                .when(TAG_REPO).findByObjectTypeAndObjectId(anyString(), anyLong());
        doAnswer(inv -> live(ATTACHMENTS, inv.getArgument(0), inv.getArgument(1)))
                .when(ATTACHMENT_REPO).findByObjectTypeAndObjectId(anyString(), anyLong());
        doAnswer(inv -> NOTES.stream()
                .filter(n -> !n.isDeletedFlag()
                        && n.getRelatedObjectType().equals(inv.getArgument(0))
                        && n.getRelatedObjectId().equals(inv.getArgument(1)))
                .collect(Collectors.toList()))
                .when(NOTE_REPO).findByRelatedObjectTypeAndRelatedObjectId(anyString(), anyLong());

        // save 与 flush 是可注入失败的步骤;实体状态已由 markDeleted 原地修改。
        doAnswer(inv -> step(inv.getArgument(0))).when(RACI_REPO).save(any(Raci.class));
        doAnswer(inv -> step(inv.getArgument(0))).when(TAG_REPO).save(any(ObjectTag.class));
        doAnswer(inv -> step(inv.getArgument(0))).when(NOTE_REPO).save(any(Note.class));
        doAnswer(inv -> step(inv.getArgument(0))).when(ATTACHMENT_REPO).save(any(Attachment.class));
        doAnswer(inv -> step(null)).when(RACI_REPO).flush();

        AnnotationConfigApplicationContext ctx = new AnnotationConfigApplicationContext(TestConfig.class);
        SERVICE = ctx.getBean(SoftDeleteService.class);
    }

    private static <E extends BaseEntity> List<E> live(List<E> store, String type, Long id) {
        return store.stream().filter(e -> !e.isDeletedFlag() && matches(e, type, id)).collect(Collectors.toList());
    }

    private static boolean matches(BaseEntity e, String type, Long id) {
        if (e instanceof Raci r) {
            return r.getObjectType().equals(type) && r.getObjectId().equals(id);
        }
        if (e instanceof ObjectTag t) {
            return t.getObjectType().equals(type) && t.getObjectId().equals(id);
        }
        if (e instanceof Attachment a) {
            return a.getObjectType().equals(type) && a.getObjectId().equals(id);
        }
        return false;
    }

    private static Object step(Object result) {
        stepCounter++;
        if (failStep != 0 && stepCounter == failStep) {
            throw new IllegalStateException("injected failure at step " + failStep);
        }
        return result;
    }

    // ---------------------------------------------------------------- 事务

    @Configuration
    @EnableTransactionManagement
    static class TestConfig {
        @Bean
        PlatformTransactionManager transactionManager() {
            return new SnapshotTransactionManager();
        }

        @Bean
        RaciRepository raciRepository() {
            return RACI_REPO;
        }

        @Bean
        NoteRepository noteRepository() {
            return NOTE_REPO;
        }

        @Bean
        ObjectTagRepository objectTagRepository() {
            return TAG_REPO;
        }

        @Bean
        AttachmentRepository attachmentRepository() {
            return ATTACHMENT_REPO;
        }

        @Bean
        SoftDeleteService softDeleteService() {
            return new SoftDeleteService(RACI_REPO, NOTE_REPO, TAG_REPO, ATTACHMENT_REPO);
        }
    }

    /** 开始事务时快照全部删除标记,回滚时恢复,提交时不做任何事。 */
    static class SnapshotTransactionManager extends AbstractPlatformTransactionManager {
        private Map<BaseEntity, Boolean> snapshot;
        private boolean ownerSnapshot;

        @Override
        protected Object doGetTransaction() {
            return new Object();
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
            snapshot = new IdentityHashMap<>();
            allEntities().forEach(e -> snapshot.put(e, e.isDeletedFlag()));
            ownerSnapshot = OWNER_DELETED[0];
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
            snapshot = null;
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
            snapshot.forEach(SoftDeleteCascadePropertyTest::setDeleted);
            OWNER_DELETED[0] = ownerSnapshot;
            snapshot = null;
        }
    }

    private static List<BaseEntity> allEntities() {
        List<BaseEntity> all = new ArrayList<>();
        all.addAll(RACIS);
        all.addAll(TAGS);
        all.addAll(NOTES);
        all.addAll(ATTACHMENTS);
        return all;
    }

    private static void setDeleted(BaseEntity e, boolean value) {
        try {
            Field f = BaseEntity.class.getDeclaredField("deletedFlag");
            f.setAccessible(true);
            f.setBoolean(e, value);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static <T extends BaseEntity> T withId(T entity) {
        try {
            Field f = entity.getClass().getDeclaredField("id");
            f.setAccessible(true);
            f.set(entity, idSeq++);
            return entity;
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }

    // ---------------------------------------------------------------- 夹具

    private record Fixture(List<BaseEntity> related, List<BaseEntity> unrelated) {
    }

    private static Fixture seed(DomainObjectType type, long objectId, int racis, int tags, int notes,
                                int attachmentsPerNote, int directAttachments) {
        RACIS.clear();
        TAGS.clear();
        NOTES.clear();
        ATTACHMENTS.clear();
        OWNER_DELETED[0] = false;
        stepCounter = 0;
        failStep = 0;

        List<BaseEntity> related = new ArrayList<>();
        List<BaseEntity> unrelated = new ArrayList<>();
        String code = type.name();

        for (int i = 0; i < racis && type.supportsRaci(); i++) {
            Raci r = withId(new Raci(code, objectId, 1L + i, "R", 1L));
            RACIS.add(r);
            related.add(r);
        }
        for (int i = 0; i < tags && type.supportsObjectTag(); i++) {
            ObjectTag t = withId(new ObjectTag(100L + i, code, objectId));
            TAGS.add(t);
            related.add(t);
        }
        for (int i = 0; i < notes && type.supportsNote(); i++) {
            Note n = withId(new Note("body" + i, code, objectId, 1L));
            NOTES.add(n);
            related.add(n);
            for (int j = 0; j < attachmentsPerNote; j++) {
                Attachment a = withId(newAttachment(DomainObjectType.NOTE.name(), n.getId()));
                ATTACHMENTS.add(a);
                related.add(a);
            }
        }
        for (int i = 0; i < directAttachments && type.supportsAttachment(); i++) {
            Attachment a = withId(newAttachment(code, objectId));
            ATTACHMENTS.add(a);
            related.add(a);
        }

        // 无关记录:同类型不同 id、同 id 不同类型、无关 Note 及其附件。
        DomainObjectType other = DomainObjectType.values()[(type.ordinal() + 1) % DomainObjectType.values().length];
        for (String[] spec : new String[][] {{code, "other-id"}, {other.name(), "same-id"}}) {
            long id = spec[1].equals("other-id") ? objectId + 1 : objectId;
            Raci r = withId(new Raci(spec[0], id, 1L, "A", 1L));
            ObjectTag t = withId(new ObjectTag(200L, spec[0], id));
            Note n = withId(new Note("unrelated", spec[0], id, 1L));
            Attachment direct = withId(newAttachment(spec[0], id));
            Attachment ofNote = withId(newAttachment(DomainObjectType.NOTE.name(), n.getId()));
            RACIS.add(r);
            TAGS.add(t);
            NOTES.add(n);
            ATTACHMENTS.add(direct);
            ATTACHMENTS.add(ofNote);
            unrelated.addAll(List.of(r, t, n, direct, ofNote));
        }
        return new Fixture(related, unrelated);
    }

    private static Attachment newAttachment(String type, Long id) {
        return new Attachment(type, id, "GENERAL", "f.txt", 1L, "text/plain", "key", "hash", 1L, 1L);
    }

    private static void ownerDelete() {
        OWNER_DELETED[0] = true;
    }

    // ---------------------------------------------------------------- 属性

    // Feature: taskwise-core, Property 3: 对象删除级联软删除多态关联,且该过程是原子的
    @Property
    void cascadeSoftDeletesAllPolymorphicAssociationsAndOnlyThose(
            @ForAll DomainObjectType type,
            @ForAll @LongRange(min = 1, max = 1000) long objectId,
            @ForAll @IntRange(min = 0, max = 3) int racis,
            @ForAll @IntRange(min = 0, max = 3) int tags,
            @ForAll @IntRange(min = 0, max = 3) int notes,
            @ForAll @IntRange(min = 0, max = 2) int attachmentsPerNote,
            @ForAll @IntRange(min = 0, max = 3) int directAttachments) {
        Fixture fx = seed(type, objectId, racis, tags, notes, attachmentsPerNote, directAttachments);
        int total = allEntities().size();

        SERVICE.softDelete(type, objectId, SoftDeleteCascadePropertyTest::ownerDelete);

        assertThat(OWNER_DELETED[0]).isTrue();
        assertThat(fx.related()).allMatch(BaseEntity::isDeletedFlag);
        assertThat(fx.unrelated()).noneMatch(BaseEntity::isDeletedFlag);
        // 软删除保留数据:记录仍在存储中。
        assertThat(allEntities()).hasSize(total);
    }

    // Feature: taskwise-core, Property 3: 对象删除级联软删除多态关联,且该过程是原子的
    @Property
    void failureAtAnyStepRollsBackOwnerAndAllAssociations(
            @ForAll DomainObjectType type,
            @ForAll @LongRange(min = 1, max = 1000) long objectId,
            @ForAll @IntRange(min = 0, max = 3) int racis,
            @ForAll @IntRange(min = 0, max = 3) int tags,
            @ForAll @IntRange(min = 0, max = 3) int notes,
            @ForAll @IntRange(min = 0, max = 2) int attachmentsPerNote,
            @ForAll @IntRange(min = 0, max = 3) int directAttachments,
            @ForAll @IntRange(min = 0, max = 1000) int failureSelector) {
        Fixture fx = seed(type, objectId, racis, tags, notes, attachmentsPerNote, directAttachments);
        // 步骤 = 每条关联记录一次 save,外加末尾的一次 flush。
        int steps = fx.related().size() + 1;
        failStep = failureSelector % steps + 1;

        assertThatThrownBy(() -> SERVICE.softDelete(type, objectId, SoftDeleteCascadePropertyTest::ownerDelete))
                .isInstanceOf(IllegalStateException.class);

        assertThat(OWNER_DELETED[0]).isFalse();
        assertThat(allEntities()).noneMatch(BaseEntity::isDeletedFlag);
    }
}
