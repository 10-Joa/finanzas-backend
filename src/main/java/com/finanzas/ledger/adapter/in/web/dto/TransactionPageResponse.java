package com.finanzas.ledger.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/** {@code nextCursor} no aparece cuando ya no hay más páginas. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TransactionPageResponse(List<TransactionResponse> items, String nextCursor) {
}
