package com.finanzas.shared.web;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marca el parámetro de un controlador de negocio que recibe el {@code WorkspaceAccess} (espacio activo y rol) que dejó
 * el filtro de {@code X-Workspace-Id}. Así el workspaceId sale de la membresía comprobada, nunca de un dato del cliente.
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface CurrentWorkspace {
}
