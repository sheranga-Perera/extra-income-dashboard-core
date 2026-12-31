package com.phx.ei.moderation.repository;

import com.phx.ei.moderation.dto.ModerationReportResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Reads/writes core-owned tables (reports, job_posts, users, profiles) with plain SQL (decision D1: shared DB).
 * Deliberately not JPA entities, so dashboard's ddl-auto never alters core's tables.
 */
@Repository
@RequiredArgsConstructor
public class ModerationRepository {

    private static final String SELECT_REPORTS = """
            SELECT r.id, r.reporter_user_id, u.username AS reporter_username,
                   COALESCE(rcp.company_name, rip.full_name) AS reporter_name,
                   r.target_type, r.target_id,
                   CASE r.target_type
                       WHEN 'JOB' THEN jp.title
                       WHEN 'COMPANY' THEN cp.company_name
                       WHEN 'INDIVIDUAL' THEN ip.full_name
                       WHEN 'APPLICATION' THEN CONCAT(COALESCE(aip.full_name, 'Applicant'), ' – ', ajp.title)
                   END AS target_label,
                   jp.status AS job_status,
                   r.reason, r.details, r.status, r.resolution_note, r.resolved_by_admin_id, r.created_at, r.resolved_at
            FROM reports r
            JOIN users u ON u.id = r.reporter_user_id
            LEFT JOIN company_profiles rcp ON rcp.user_id = r.reporter_user_id AND rcp.deleted = 0
            LEFT JOIN individual_profiles rip ON rip.user_id = r.reporter_user_id AND rip.deleted = 0
            LEFT JOIN job_posts jp ON r.target_type = 'JOB' AND jp.id = r.target_id
            LEFT JOIN company_profiles cp ON r.target_type = 'COMPANY' AND cp.user_id = r.target_id AND cp.deleted = 0
            LEFT JOIN individual_profiles ip ON r.target_type = 'INDIVIDUAL' AND ip.user_id = r.target_id AND ip.deleted = 0
            LEFT JOIN job_applications ja ON r.target_type = 'APPLICATION' AND ja.id = r.target_id
            LEFT JOIN job_posts ajp ON ajp.id = ja.job_post_id
            LEFT JOIN individual_profiles aip ON aip.user_id = ja.individual_user_id AND aip.deleted = 0
            WHERE r.deleted = 0
            """;

    private static final RowMapper<ModerationReportResponse> ROW_MAPPER = (rs, rowNum) -> new ModerationReportResponse(
            rs.getObject("id", UUID.class),
            rs.getObject("reporter_user_id", UUID.class),
            rs.getString("reporter_username"),
            rs.getString("reporter_name"),
            rs.getString("target_type"),
            rs.getObject("target_id", UUID.class),
            rs.getString("target_label"),
            rs.getString("job_status"),
            rs.getString("reason"),
            rs.getString("details"),
            rs.getString("status"),
            rs.getString("resolution_note"),
            rs.getObject("resolved_by_admin_id", UUID.class),
            toLocalDateTime(rs.getTimestamp("created_at")),
            toLocalDateTime(rs.getTimestamp("resolved_at"))
    );

    private final NamedParameterJdbcTemplate jdbc;

    /** status null = all statuses. Built conditionally: `:p IS NULL` with a null param fails on PostgreSQL (see QA Q1). */
    public List<ModerationReportResponse> findReports(String status, int offset, int limit) {
        MapSqlParameterSource params = new MapSqlParameterSource("limit", limit).addValue("offset", offset);
        // id breaks created_at ties so pages never overlap.
        return jdbc.query(SELECT_REPORTS + statusFilter(status, params) + " ORDER BY r.created_at DESC, r.id LIMIT :limit OFFSET :offset",
                params, ROW_MAPPER);
    }

    public long countReports(String status) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM reports r JOIN users u ON u.id = r.reporter_user_id WHERE r.deleted = 0"
                        + statusFilter(status, params), params, Long.class);
        return count == null ? 0 : count;
    }

    private static String statusFilter(String status, MapSqlParameterSource params) {
        if (status == null) {
            return "";
        }
        params.addValue("status", status);
        return " AND r.status = :status";
    }

    public Optional<ModerationReportResponse> findReport(UUID id) {
        return jdbc.query(SELECT_REPORTS + " AND r.id = :id", new MapSqlParameterSource("id", id), ROW_MAPPER)
                .stream().findFirst();
    }

    /** Closes an OPEN report; returns false if it was not OPEN any more (concurrent decision). */
    public boolean closeReport(UUID id, String status, String note, UUID adminId, LocalDateTime now) {
        int updated = jdbc.update("""
                UPDATE reports
                SET status = :status, resolution_note = :note, resolved_by_admin_id = :adminId, resolved_at = :now
                WHERE id = :id AND status = 'OPEN' AND deleted = 0
                """, new MapSqlParameterSource()
                .addValue("id", id)
                .addValue("status", status)
                .addValue("note", note)
                .addValue("adminId", adminId)
                .addValue("now", Timestamp.valueOf(now)));
        return updated == 1;
    }

    /** In-app notification to the reporter in core's notifications table (core NotificationType.REPORT_OUTCOME). */
    public void notifyReporter(UUID userId, String outcome, String note, LocalDateTime now) {
        jdbc.update("""
                INSERT INTO notifications (id, user_id, type, title, body, link, created_at)
                VALUES (:id, :userId, 'REPORT_OUTCOME', :outcome, :note, '/profile', :now)
                """, new MapSqlParameterSource()
                .addValue("id", UUID.randomUUID())
                .addValue("userId", userId)
                .addValue("outcome", outcome)
                .addValue("note", note)
                .addValue("now", Timestamp.valueOf(now)));
    }

    /** Returns false if the job no longer exists. */
    public boolean hideJob(UUID jobId, LocalDateTime now) {
        int updated = jdbc.update(
                "UPDATE job_posts SET status = 'HIDDEN', updated_at = :now WHERE id = :id AND deleted = 0",
                new MapSqlParameterSource().addValue("id", jobId).addValue("now", Timestamp.valueOf(now)));
        return updated == 1;
    }

    private static LocalDateTime toLocalDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }
}
