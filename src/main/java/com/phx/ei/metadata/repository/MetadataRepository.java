package com.phx.ei.metadata.repository;

import com.phx.ei.metadata.dto.MetadataItemResponse;
import com.phx.ei.metadata.dto.MetadataKind;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Reads/writes core-owned lookup tables (company_sectors, job_contract_types) with plain SQL (decision D1: shared DB).
 * Deliberately not JPA entities, so dashboard's ddl-auto never alters core's tables.
 * Table names come only from {@link MetadataKind}.
 */
@Repository
@RequiredArgsConstructor
public class MetadataRepository {

    private static final RowMapper<MetadataItemResponse> ROW_MAPPER = (rs, rowNum) -> new MetadataItemResponse(
            rs.getLong("id"),
            rs.getString("name"),
            rs.getInt("display_order"),
            rs.getInt("deleted") == 1
    );

    private final NamedParameterJdbcTemplate jdbc;

    /** Same order as core's public list (display_order, then name). */
    public List<MetadataItemResponse> findAll(MetadataKind kind) {
        return jdbc.query("SELECT id, name, display_order, deleted FROM " + kind.table()
                + " ORDER BY display_order, name", ROW_MAPPER);
    }

    public Optional<MetadataItemResponse> findById(MetadataKind kind, long id) {
        return jdbc.query("SELECT id, name, display_order, deleted FROM " + kind.table() + " WHERE id = :id",
                new MapSqlParameterSource("id", id), ROW_MAPPER).stream().findFirst();
    }

    public Optional<MetadataItemResponse> findByNameIgnoreCase(MetadataKind kind, String name) {
        return jdbc.query("SELECT id, name, display_order, deleted FROM " + kind.table() + " WHERE LOWER(name) = LOWER(:name)",
                new MapSqlParameterSource("name", name), ROW_MAPPER).stream().findFirst();
    }

    public int maxDisplayOrder(MetadataKind kind) {
        Integer max = jdbc.getJdbcTemplate().queryForObject("SELECT MAX(display_order) FROM " + kind.table(), Integer.class);
        return max == null ? 0 : max;
    }

    public long insert(MetadataKind kind, String name, int displayOrder) {
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        jdbc.update("INSERT INTO " + kind.table() + " (name, display_order, deleted) VALUES (:name, :order, 0)",
                new MapSqlParameterSource("name", name).addValue("order", displayOrder), keys, new String[]{"id"});
        return keys.getKey().longValue();
    }

    public void rename(MetadataKind kind, long id, String name) {
        jdbc.update("UPDATE " + kind.table() + " SET name = :name WHERE id = :id",
                new MapSqlParameterSource("name", name).addValue("id", id));
    }

    public void setDisplayOrder(MetadataKind kind, long id, int displayOrder) {
        jdbc.update("UPDATE " + kind.table() + " SET display_order = :order WHERE id = :id",
                new MapSqlParameterSource("order", displayOrder).addValue("id", id));
    }

    public void setHidden(MetadataKind kind, long id, boolean hidden) {
        jdbc.update("UPDATE " + kind.table() + " SET deleted = :deleted WHERE id = :id",
                new MapSqlParameterSource("deleted", hidden ? 1 : 0).addValue("id", id));
    }
}
