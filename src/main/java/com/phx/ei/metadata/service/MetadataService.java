package com.phx.ei.metadata.service;

import com.phx.ei.admin.entity.AdminUser;
import com.phx.ei.audit.entity.AdminAction;
import com.phx.ei.audit.service.AdminActionLogService;
import com.phx.ei.metadata.dto.MetadataItemResponse;
import com.phx.ei.metadata.dto.MetadataKind;
import com.phx.ei.metadata.repository.MetadataRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;

/**
 * Admin-managed sectors and contract types (item 8). Jobs and profiles store the name as text,
 * so a rename or hide changes only the choice lists, never existing rows.
 */
@Service
@RequiredArgsConstructor
public class MetadataService {

    static final int MAX_NAME = 255;
    static final int ORDER_STEP = 10;

    private final MetadataRepository repository;
    private final AdminActionLogService adminActionLogService;

    public List<MetadataItemResponse> list(MetadataKind kind) {
        return repository.findAll(kind);
    }

    /** Adding a name that exists but is hidden brings it back instead of failing on the unique name. */
    @Transactional
    public MetadataItemResponse add(MetadataKind kind, String rawName, AdminUser admin) {
        String name = validName(rawName);
        var existing = repository.findByNameIgnoreCase(kind, name);
        if (existing.isPresent()) {
            if (!existing.get().hidden()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "\"" + existing.get().name() + "\" already exists.");
            }
            return restore(kind, existing.get().id(), admin);
        }
        long id = repository.insert(kind, name, repository.maxDisplayOrder(kind) + ORDER_STEP);
        adminActionLogService.record(admin, AdminAction.METADATA_ADDED, kind.auditTarget(), id, name);
        return get(kind, id);
    }

    @Transactional
    public MetadataItemResponse rename(MetadataKind kind, long id, String rawName, AdminUser admin) {
        MetadataItemResponse item = get(kind, id);
        String name = validName(rawName);
        if (name.equals(item.name())) {
            return item;
        }
        repository.findByNameIgnoreCase(kind, name)
                .filter(other -> other.id() != id)
                .ifPresent(other -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "\"" + other.name() + "\" already exists"
                            + (other.hidden() ? " (hidden). Restore it instead." : "."));
                });
        repository.rename(kind, id, name);
        adminActionLogService.record(admin, AdminAction.METADATA_UPDATED, kind.auditTarget(), id,
                "Renamed \"" + item.name() + "\" to \"" + name + "\"");
        return get(kind, id);
    }

    /** Swaps a visible entry with its visible neighbour, then renumbers the visible list in steps of 10. */
    @Transactional
    public List<MetadataItemResponse> move(MetadataKind kind, long id, String direction, AdminUser admin) {
        int step = switch (direction == null ? "" : direction) {
            case "up" -> -1;
            case "down" -> 1;
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Direction must be up or down.");
        };
        List<MetadataItemResponse> visible = new ArrayList<>(repository.findAll(kind).stream().filter(i -> !i.hidden()).toList());
        int index = -1;
        for (int i = 0; i < visible.size(); i++) {
            if (visible.get(i).id() == id) {
                index = i;
            }
        }
        if (index < 0) {
            get(kind, id); // 404 when missing
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Hidden entries can't be moved.");
        }
        int target = index + step;
        if (target < 0 || target >= visible.size()) {
            return repository.findAll(kind);
        }
        MetadataItemResponse moved = visible.get(index);
        visible.set(index, visible.get(target));
        visible.set(target, moved);
        for (int i = 0; i < visible.size(); i++) {
            int order = (i + 1) * ORDER_STEP;
            if (visible.get(i).displayOrder() != order) {
                repository.setDisplayOrder(kind, visible.get(i).id(), order);
            }
        }
        adminActionLogService.record(admin, AdminAction.METADATA_UPDATED, kind.auditTarget(), id,
                "Moved \"" + moved.name() + "\" " + direction + " to position " + (target + 1));
        return repository.findAll(kind);
    }

    @Transactional
    public MetadataItemResponse hide(MetadataKind kind, long id, AdminUser admin) {
        MetadataItemResponse item = get(kind, id);
        if (item.hidden()) {
            return item;
        }
        repository.setHidden(kind, id, true);
        adminActionLogService.record(admin, AdminAction.METADATA_HIDDEN, kind.auditTarget(), id, item.name());
        return get(kind, id);
    }

    @Transactional
    public MetadataItemResponse restore(MetadataKind kind, long id, AdminUser admin) {
        MetadataItemResponse item = get(kind, id);
        if (!item.hidden()) {
            return item;
        }
        repository.setHidden(kind, id, false);
        adminActionLogService.record(admin, AdminAction.METADATA_RESTORED, kind.auditTarget(), id, item.name());
        return get(kind, id);
    }

    private MetadataItemResponse get(MetadataKind kind, long id) {
        return repository.findById(kind, id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Entry not found."));
    }

    private static String validName(String raw) {
        String name = raw == null ? "" : raw.trim().replaceAll("\\s+", " ");
        if (name.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Name is required.");
        }
        if (name.length() > MAX_NAME) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Name must be at most " + MAX_NAME + " characters.");
        }
        return name;
    }
}
