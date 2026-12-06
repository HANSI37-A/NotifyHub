package com.notifyhub.template;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TemplateRepository extends JpaRepository<Template, UUID> {

    Optional<Template> findByIdAndTenantId(UUID id, UUID tenantId);

    List<Template> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);

    boolean existsByTenantIdAndName(UUID tenantId, String name);
}
