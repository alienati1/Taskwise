package com.taskwise.testsupport.optlock;

import com.taskwise.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** 仅用于属性测试的最小实体:继承 BaseEntity 以验证 Audit_Fields 与 ROW_VERSION 乐观锁。 */
@Entity
@Table(name = "PROBE_ITEM")
@SQLRestriction("DELETED_FLAG = false")
public class ProbeItem extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ITEM_ID")
    private Long itemId;

    @Column(name = "ITEM_NAME", nullable = false)
    private String itemName;

    @Column(name = "QTY", nullable = false)
    private int qty;

    protected ProbeItem() {
    }

    public ProbeItem(String itemName, int qty) {
        this.itemName = itemName;
        this.qty = qty;
    }

    public Long getItemId() {
        return itemId;
    }

    public String getItemName() {
        return itemName;
    }

    public void setItemName(String itemName) {
        this.itemName = itemName;
    }

    public int getQty() {
        return qty;
    }

    public void setQty(int qty) {
        this.qty = qty;
    }
}
