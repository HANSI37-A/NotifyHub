package com.notifyhub.template;

import com.notifyhub.common.ConflictException;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TemplateService {

    private final TemplateRepository templateRepository;

    public TemplateService(TemplateRepository templateRepository) {
        this.templateRepository = templateRepository;
    }

    @Transactional
    public Template create(UUID tenantId, CreateTemplateRequest request) {
        String name = request.name().trim();
        if (templateRepository.existsByTenantIdAndName(tenantId, name)) {
            throw new ConflictException("A template named '" + name + "' already exists");
        }
        Template template = new Template();
        template.setTenantId(tenantId);
        template.setName(name);
        template.setChannel(request.channel());
        template.setSubject(request.subject());
        template.setBody(request.body());
        return templateRepository.save(template);
    }

    @Transactional(readOnly = true)
    public List<Template> list(UUID tenantId) {
        return templateRepository.findByTenantIdOrderByCreatedAtDesc(tenantId);
    }
}
