package com.finanzas.ledger.application.port.in;

import java.util.UUID;

/** Datos de una categoría al crearla o editarla. parentId vacío = categoría de primer nivel. */
public record CategoryCommand(String name, String kind, UUID parentId) {
}
