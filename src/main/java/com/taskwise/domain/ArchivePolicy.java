package com.taskwise.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** ARCHIVE_POLICY 归档策略,每个组织一条(需求 23.1)。 */
@Entity
@Table(name = "ARCHIVE_POLICY")
@SQLRestriction("DELETED_FLAG = false")
public class ArchivePolicy extends BaseEntity {

    public static final int DEFAULT_HOT_DAYS = 90;
    public static final int MIN_HOT_DAYS = 1;
    public static final int MAX_HOT_DAYS = 3650;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ARCHIVE_POLICY_ID")
    private Long id;

    @Column(name = "ORG_ID", nullable = false, updatable = false)
    private Long orgId;

    @Column(name = "ARCHIVE_HOT_DAYS", nullable = false)
    private int hotDays = DEFAULT_HOT_DAYS;

    @Column(name = "ARCHIVE_ENABLED_FLAG", nullable = false)
    private boolean enabled = true;

    protected ArchivePolicy() {
    }

    public ArchivePolicy(Long orgId) {
        this.orgId = orgId;
    }

    public Long getId() {
        return id;
    }

    public Long getOrgId() {
        return orgId;
    }

    public int getHotDays() {
        return hotDays;
    }

    public void setHotDays(int hotDays) {
        this.hotDays = hotDays;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }
}
