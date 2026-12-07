package com.taskwise.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** 项目枚举项(最小映射)。(PROJECT_ID, ENUM_ITEM_FIELD, ENUM_ITEM_CODE) 唯一,编码创建后不可改。 */
@Entity
@Table(name = "ENUM_ITEM")
@SQLRestriction("DELETED_FLAG = false")
public class EnumItem extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ENUM_ITEM_ID")
    private Long enumItemId;

    @Column(name = "PROJECT_ID", nullable = false, updatable = false)
    private Long projectId;

    @Column(name = "ENUM_ITEM_FIELD", nullable = false, updatable = false)
    private String enumItemField;

    @Column(name = "ENUM_ITEM_CODE", nullable = false, updatable = false)
    private String enumItemCode;

    @Column(name = "ENUM_ITEM_NAME", nullable = false)
    private String enumItemName;

    @Column(name = "ENUM_ITEM_SORT_NO", nullable = false)
    private Integer enumItemSortNo;

    @Column(name = "ENUM_ITEM_ENABLED_FLAG", nullable = false)
    private boolean enumItemEnabledFlag = true;

    protected EnumItem() {
    }

    public EnumItem(Long projectId, String enumItemField, String enumItemCode, String enumItemName,
            Integer enumItemSortNo) {
        this.projectId = projectId;
        this.enumItemField = enumItemField;
        this.enumItemCode = enumItemCode;
        this.enumItemName = enumItemName;
        this.enumItemSortNo = enumItemSortNo;
    }

    public Long getEnumItemId() {
        return enumItemId;
    }

    public Long getProjectId() {
        return projectId;
    }

    public String getEnumItemField() {
        return enumItemField;
    }

    public String getEnumItemCode() {
        return enumItemCode;
    }

    public String getEnumItemName() {
        return enumItemName;
    }

    public void setEnumItemName(String enumItemName) {
        this.enumItemName = enumItemName;
    }

    public Integer getEnumItemSortNo() {
        return enumItemSortNo;
    }

    public void setEnumItemSortNo(Integer enumItemSortNo) {
        this.enumItemSortNo = enumItemSortNo;
    }

    public boolean isEnumItemEnabledFlag() {
        return enumItemEnabledFlag;
    }

    public void setEnumItemEnabledFlag(boolean enumItemEnabledFlag) {
        this.enumItemEnabledFlag = enumItemEnabledFlag;
    }
}
