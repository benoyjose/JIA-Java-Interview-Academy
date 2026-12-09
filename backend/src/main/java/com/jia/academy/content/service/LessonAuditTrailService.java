package com.jia.academy.content.service;

import com.jia.academy.content.api.ContentAuthoringDtos.PageResult;
import com.jia.academy.security.CurrentUser;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class LessonAuditTrailService {
    private final JdbcTemplate jdbc;

    public LessonAuditTrailService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public PageResult<AuditTrailItem> history(CurrentUser actor, UUID lessonId, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Audit page must be non-negative and size must be between 1 and 100");
        }
        UUID academyId = primaryAcademyId(actor);
        Boolean exists = jdbc.queryForObject("""
                SELECT EXISTS(
                    SELECT 1 FROM lessons l
                    JOIN categories c ON c.id=l.category_id
                    JOIN technologies tech ON tech.id=c.technology_id
                    WHERE l.id=? AND tech.academy_id=?
                )
                """, Boolean.class, lessonId, academyId);
        if (!Boolean.TRUE.equals(exists)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Lesson not found");
        }

        long totalItems = jdbc.queryForObject("""
                SELECT COUNT(*) FROM audit_events
                WHERE academy_id=? AND entity_type='LESSON' AND entity_id=?
                """, Long.class, academyId, lessonId);
        long offset = (long) page * size;
        List<AuditTrailItem> items = jdbc.query("""
                SELECT e.id,e.actor_user_id,COALESCE(u.name,'System') AS actor_name,
                       e.action,e.entity_type,e.entity_id,e.metadata_json::text AS metadata_json,e.occurred_at
                FROM audit_events e
                LEFT JOIN users u ON u.id=e.actor_user_id
                WHERE e.academy_id=? AND e.entity_type='LESSON' AND e.entity_id=?
                ORDER BY e.occurred_at DESC,e.id DESC
                LIMIT ? OFFSET ?
                """, (rs, row) -> new AuditTrailItem(
                rs.getObject("id", UUID.class),
                rs.getObject("actor_user_id", UUID.class),
                rs.getString("actor_name"),
                rs.getString("action"),
                rs.getString("entity_type"),
                rs.getObject("entity_id", UUID.class),
                rs.getString("metadata_json"),
                rs.getTimestamp("occurred_at").toInstant()),
                academyId, lessonId, size, offset);
        int totalPages = totalItems == 0 ? 0 : (int) ((totalItems + size - 1) / size);
        return new PageResult<>(items, page, size, totalItems, totalPages);
    }

    private static UUID primaryAcademyId(CurrentUser actor) {
        if (actor == null || actor.academyIds() == null || actor.academyIds().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "An active academy membership is required");
        }
        return actor.academyIds().getFirst();
    }

    public record AuditTrailItem(UUID eventId, UUID actorId, String actorName, String action,
            String entityType, UUID entityId, String metadataJson, Instant occurredAt) {}
}
