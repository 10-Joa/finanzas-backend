package com.finanzas.ledger.application.port.out;

import com.finanzas.ledger.domain.Category;
import com.finanzas.ledger.domain.CategoryKind;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Toda consulta lleva el espacio: una categoría de otro espacio no existe para quien pregunta. */
public interface CategoryRepository {

    Mono<Category> save(Category category);

    Mono<Category> update(Category category);

    /** La categoría, o vacío si no existe en el espacio o fue borrada. */
    Mono<Category> findById(WorkspaceId workspaceId, UUID id);

    /** Las no borradas (archivadas incluidas) en el orden de creación; {@code kind} null = ambos tipos. */
    Flux<Category> findAll(WorkspaceId workspaceId, CategoryKind kind);

    /** Subcategorías directas (no borradas). */
    Flux<Category> findChildren(WorkspaceId workspaceId, UUID parentId);

    /** ¿Hay otra categoría (no borrada) con ese nombre, mismo tipo y mismo padre, sin distinguir mayúsculas? */
    Mono<Boolean> existsByName(WorkspaceId workspaceId, CategoryKind kind, String name, UUID parentId, UUID excludeId);

    /** Borrado lógico. */
    Mono<Void> markDeleted(WorkspaceId workspaceId, UUID id, Instant at);

    /** ¿El espacio tiene o tuvo alguna categoría (borradas incluidas)? Evita volver a sembrar lo que la persona borró. */
    Mono<Boolean> hasAny(WorkspaceId workspaceId);

    /** Inserta en ese orden (la marca de creación avanza un milisegundo por categoría); ignora las que choquen con una existente. */
    Mono<Void> saveDefaults(WorkspaceId workspaceId, List<Category> categories, Instant firstCreatedAt);

    /** Espacios (no borrados) sin ninguna categoría. */
    Flux<WorkspaceId> findWorkspacesWithoutCategories();
}
