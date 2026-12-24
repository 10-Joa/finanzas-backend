package com.finanzas.ledger.adapter.in.web;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.ledger.adapter.in.web.dto.ExchangeRateRequest;
import com.finanzas.ledger.adapter.in.web.dto.ExchangeRateResponse;
import com.finanzas.ledger.adapter.in.web.mapper.LedgerWebMapper;
import com.finanzas.ledger.application.port.in.ExchangeRateCommand;
import com.finanzas.ledger.application.port.in.ManageExchangeRatesUseCase;
import com.finanzas.shared.web.CurrentWorkspace;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Adaptador de entrada HTTP de tipos de cambio. El espacio sale de {@code @CurrentWorkspace}; el rol lo exige el caso de uso. */
@RestController
@RequestMapping("/api/v1/exchange-rates")
class ExchangeRateController {

    private final ManageExchangeRatesUseCase rates;

    ExchangeRateController(ManageExchangeRatesUseCase rates) {
        this.rates = rates;
    }

    @GetMapping
    Flux<ExchangeRateResponse> list(@CurrentWorkspace WorkspaceAccess access, @RequestParam(required = false) String from,
                                    @RequestParam(required = false) String to) {
        return rates.list(access, from, to).map(LedgerWebMapper::toResponse);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Mono<ExchangeRateResponse> create(@CurrentWorkspace WorkspaceAccess access, @Valid @RequestBody ExchangeRateRequest body) {
        return rates.create(access, command(body)).map(LedgerWebMapper::toResponse);
    }

    @PutMapping
    Mono<ExchangeRateResponse> set(@CurrentWorkspace WorkspaceAccess access, @Valid @RequestBody ExchangeRateRequest body) {
        return rates.set(access, command(body)).map(LedgerWebMapper::toResponse);
    }

    private static ExchangeRateCommand command(ExchangeRateRequest body) {
        return new ExchangeRateCommand(body.fromCurrency(), body.toCurrency(), body.date(), body.rate());
    }
}
