package com.finanzas.ledger.domain;

import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Categoría de ingresos o egresos. Admite UN nivel de subcategorías (categoría → subcategoría): así no puede haber
 * ciclos y encaja con las pantallas. La subcategoría es del mismo tipo que su padre.
 */
public record Category(UUID id, WorkspaceId workspaceId, UUID parentId, String name, CategoryKind kind, boolean archived) {

    public static final int MAX_NAME_LENGTH = 80;

    public Category {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(workspaceId, "workspaceId");
        Objects.requireNonNull(kind, "kind");
        name = cleanName(name);
    }

    /** {@code parent} es la categoría padre ya cargada (o null si es de primer nivel). */
    public static Category create(WorkspaceId workspaceId, String name, CategoryKind kind, Category parent) {
        UUID parentId = checkParent(workspaceId, null, kind, parent);
        return new Category(UUID.randomUUID(), workspaceId, parentId, name, kind, false);
    }

    /** Reemplaza los datos editables (PUT); conserva id, espacio y si está archivada. */
    public Category withChanges(String newName, CategoryKind newKind, Category newParent) {
        UUID newParentId = checkParent(workspaceId, id, newKind, newParent);
        return new Category(id, workspaceId, newParentId, newName, newKind, archived);
    }

    public Category archive() {
        return new Category(id, workspaceId, parentId, name, kind, true);
    }

    public Category reactivate() {
        return new Category(id, workspaceId, parentId, name, kind, false);
    }

    public boolean isRoot() {
        return parentId == null;
    }

    /** Clave para comparar nombres sin distinguir mayúsculas, igual que el índice único de la base. */
    public static String nameKey(String name) {
        return name.strip().toLowerCase(Locale.ROOT);
    }

    private static UUID checkParent(WorkspaceId workspaceId, UUID ownId, CategoryKind kind, Category parent) {
        if (parent == null) {
            return null;
        }
        if (!parent.workspaceId().equals(workspaceId)) {
            throw new IllegalArgumentException("La categoría padre es de otro espacio");
        }
        if (parent.id().equals(ownId)) {
            throw new ValidationException("parentId", "Una categoría no puede ser su propio padre");
        }
        if (!parent.isRoot()) {
            throw new ValidationException("parentId", "Solo se admite un nivel de subcategorías");
        }
        if (parent.kind() != kind) {
            throw new BusinessRuleException("CATEGORY_KIND_MISMATCH",
                    "La subcategoría debe ser del mismo tipo que su categoría padre");
        }
        return parent.id();
    }

    private static String cleanName(String name) {
        if (name == null || name.isBlank()) {
            throw new ValidationException("name", "El nombre de la categoría es obligatorio");
        }
        String clean = name.strip();
        if (clean.length() > MAX_NAME_LENGTH) {
            throw new ValidationException("name", "El nombre admite hasta " + MAX_NAME_LENGTH + " caracteres");
        }
        return clean;
    }
}
