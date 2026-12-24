package com.finanzas.ledger.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.ledger.application.port.in.ExchangeRateCommand;
import com.finanzas.ledger.application.port.in.ManageExchangeRatesUseCase;
import com.finanzas.ledger.application.port.out.ExchangeRateRepository;
import com.finanzas.ledger.domain.ExchangeRate;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.ValidationException;
import java.util.Currency;
import java.util.Locale;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
class ExchangeRatesService implements ManageExchangeRatesUseCase {

    private static final Logger log = LoggerFactory.getLogger(ExchangeRatesService.class);

    private final ExchangeRateRepository rates;
    private final ChangeLog changes;

    ExchangeRatesService(ExchangeRateRepository rates, ChangeLog changes) {
        this.rates = rates;
        this.changes = changes;
    }

    @Override
    public Flux<ExchangeRate> list(WorkspaceAccess access, String from, String to) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.VIEWER);
            return Mono.just(new Currency[] {currency(from, "from", false), currency(to, "to", false)});
        }).flatMapMany(pair -> rates.list(access.workspaceId(), pair[0], pair[1]));
    }

    @Override
    public Mono<ExchangeRate> create(WorkspaceAccess access, ExchangeRateCommand command) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            ExchangeRate rate = manual(command);
            return rates.save(access.workspaceId(), rate)
                    .flatMap(saved -> changes.created(access, "exchange_rate", saved.id(), saved).thenReturn(saved))
                    .onErrorMap(DuplicateKeyException.class, e -> new ConflictException("RATE_ALREADY_EXISTS",
                            "Ya hay un tipo de cambio manual para ese par y esa fecha"))
                    .doOnSuccess(saved -> logSaved(access, saved));
        });
    }

    @Override
    public Mono<ExchangeRate> set(WorkspaceAccess access, ExchangeRateCommand command) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            ExchangeRate rate = manual(command);
            // Ante igual fecha, findLatest da primero el manual: si el que llega no lo es, ese día aún no hay ninguno
            return rates.findLatest(access.workspaceId(), rate.from(), rate.to(), rate.date())
                    .filter(found -> found.date().equals(rate.date()) && found.source() == rate.source())
                    .map(Optional::of).defaultIfEmpty(Optional.empty())
                    .flatMap(before -> rates.upsert(access.workspaceId(), rate).flatMap(saved -> (before.isPresent()
                            ? changes.updated(access, "exchange_rate", saved.id(), before.get(), saved)
                            : changes.created(access, "exchange_rate", saved.id(), saved)).thenReturn(saved)))
                    .doOnSuccess(saved -> logSaved(access, saved));
        });
    }

    private static ExchangeRate manual(ExchangeRateCommand command) {
        return ExchangeRate.manual(currency(command.fromCurrency(), "fromCurrency", true),
                currency(command.toCurrency(), "toCurrency", true), command.date(), command.rate());
    }

    private static void logSaved(WorkspaceAccess access, ExchangeRate rate) {
        log.info("Tipo de cambio guardado user={} workspace={} par={}/{} fecha={}", access.userId().value(),
                access.workspaceId().value(), rate.from().getCurrencyCode(), rate.to().getCurrencyCode(), rate.date());
    }

    private static Currency currency(String code, String field, boolean required) {
        if (code == null || code.isBlank()) {
            if (required) {
                throw new ValidationException(field, "La moneda es obligatoria");
            }
            return null;
        }
        try {
            return Currency.getInstance(code.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ValidationException(field, "La moneda no es válida (use un código ISO 4217 como PEN o USD)");
        }
    }
}
