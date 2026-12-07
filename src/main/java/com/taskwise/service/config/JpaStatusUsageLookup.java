package com.taskwise.service.config;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Component;

/** 以原生 count 查询统计状态使用量。 */
@Component
public class JpaStatusUsageLookup implements StatusUsageLookup {

    private static final String[] TABLES = {"TICKET", "REQUIREMENT", "STORY", "BUG"};

    @PersistenceContext
    private EntityManager em;

    @Override
    public long countUsage(Long statusId) {
        long total = 0;
        for (String table : TABLES) {
            Number n = (Number) em
                    .createNativeQuery("SELECT COUNT(*) FROM " + table
                            + " WHERE STATUS_ID = :id AND DELETED_FLAG = false")
                    .setParameter("id", statusId)
                    .getSingleResult();
            total += n.longValue();
        }
        return total;
    }
}
