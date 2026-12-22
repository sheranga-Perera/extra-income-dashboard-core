package com.phx.ei.audit.repository;

import com.phx.ei.audit.entity.AdminActionLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface AdminActionLogRepository extends JpaRepository<AdminActionLog, UUID> {
}
