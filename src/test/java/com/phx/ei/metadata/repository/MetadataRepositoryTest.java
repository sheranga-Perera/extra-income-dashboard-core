package com.phx.ei.metadata.repository;

import com.phx.ei.metadata.dto.MetadataItemResponse;
import com.phx.ei.metadata.dto.MetadataKind;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The SQL against H2, with core's table shape (core owns the real table). */
@JdbcTest
@Import(MetadataRepository.class)
class MetadataRepositoryTest {

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private MetadataRepository repository;

    @BeforeEach
    void createTable() {
        jdbcTemplate.execute("DROP TABLE IF EXISTS job_contract_types");
        jdbcTemplate.execute("""
                CREATE TABLE job_contract_types (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    name VARCHAR(255) NOT NULL UNIQUE,
                    display_order INTEGER NOT NULL DEFAULT 0,
                    deleted INTEGER NOT NULL DEFAULT 0)""");
        jdbcTemplate.execute("INSERT INTO job_contract_types (name, display_order, deleted) VALUES ('Part-time', 10, 0), ('Full-time', 20, 0), ('Gig', 5, 1)");
    }

    @Test
    void insertFindRenameHideAndOrder() {
        MetadataKind kind = MetadataKind.CONTRACT_TYPES;
        assertEquals(List.of("Gig", "Part-time", "Full-time"), repository.findAll(kind).stream().map(MetadataItemResponse::name).toList());
        assertEquals(20, repository.maxDisplayOrder(kind));

        long id = repository.insert(kind, "Seasonal", 30);
        assertEquals(new MetadataItemResponse(id, "Seasonal", 30, false), repository.findById(kind, id).orElseThrow());
        assertEquals(id, repository.findByNameIgnoreCase(kind, "SEASONAL").orElseThrow().id());

        repository.rename(kind, id, "Seasonal work");
        repository.setDisplayOrder(kind, id, 1);
        repository.setHidden(kind, id, true);
        assertEquals(new MetadataItemResponse(id, "Seasonal work", 1, true), repository.findById(kind, id).orElseThrow());
        assertTrue(repository.findById(kind, 999).isEmpty());
    }
}
