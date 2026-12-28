package com.finanzas.imports.application.service;

import com.finanzas.imports.domain.ImportColumn;
import com.finanzas.imports.domain.RowValues;
import com.finanzas.imports.domain.Texts;
import com.finanzas.ledger.api.AccountName;
import com.finanzas.ledger.api.CategoryInfo;
import com.finanzas.ledger.api.NewTransaction;
import com.finanzas.shared.domain.ValidationException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Convierte una fila en el movimiento que pide, buscando las cuentas y la categoría por su nombre. */
final class RowInterpreter {

    private final Map<String, List<AccountName>> accounts = new HashMap<>();
    private final Map<String, List<CategoryInfo>> categories = new HashMap<>();

    RowInterpreter(List<AccountName> accounts, List<CategoryInfo> categories) {
        for (AccountName a : accounts) {
            Stream.of(a.name(), a.label(), a.englishLabel()).map(Texts::key).distinct()
                    .forEach(key -> this.accounts.computeIfAbsent(key, k -> new ArrayList<>()).add(a));
        }
        Map<UUID, String> names = categories.stream().collect(Collectors.toMap(CategoryInfo::id, CategoryInfo::name));
        for (CategoryInfo c : categories) {
            add(c.kind() + "|" + Texts.key(c.name()), c);
            if (c.parentId() != null && names.containsKey(c.parentId())) {
                add(c.kind() + "|" + Texts.key(names.get(c.parentId())) + ">" + Texts.key(c.name()), c);
            }
        }
    }

    private void add(String key, CategoryInfo category) {
        categories.computeIfAbsent(key, k -> new ArrayList<>()).add(category);
    }

    NewTransaction interpret(Map<String, String> data) {
        RowValues row = new RowValues(data);
        String type = row.type();
        boolean transfer = "TRANSFER".equals(type);
        String currency = row.text(ImportColumn.CURRENCY);
        AccountName account = account(row.text(ImportColumn.ACCOUNT), currency, "account", "Falta la cuenta");
        if (currency != null && !currency.equalsIgnoreCase(account.currency().getCurrencyCode())) {
            throw new ValidationException("currency", "La cuenta «" + account.name() + "» está en " + account.currency().getCurrencyCode()
                    + ", no en " + currency);
        }
        return new NewTransaction(type, row.date(), row.amount(), account.id(),
                transfer ? account(row.text(ImportColumn.TO_ACCOUNT), null, "toAccount", "Falta la cuenta destino").id() : null,
                transfer ? row.number(ImportColumn.TO_AMOUNT) : null, row.number(ImportColumn.EXCHANGE_RATE),
                transfer ? null : category(type, row.text(ImportColumn.CATEGORY)), row.text(ImportColumn.NOTE), null, null, row.status());
    }

    /** Si varias se llaman igual, decide la moneda de la fila y, si no basta, el nombre con su tipo: «Interbank (Cuenta de ahorro PEN)». */
    private AccountName account(String name, String currency, String field, String missing) {
        if (name == null) {
            throw new ValidationException(field, missing);
        }
        List<AccountName> found = accounts.getOrDefault(Texts.key(name), List.of());
        List<AccountName> sameCurrency = found.stream().filter(a -> a.currency().getCurrencyCode().equalsIgnoreCase(currency)).toList();
        List<AccountName> candidates = sameCurrency.isEmpty() ? found : sameCurrency;
        String example = candidates.isEmpty() ? "" : candidates.getFirst().label();
        return single(candidates, AccountName::archived, AccountName::name, name, field, new Reasons("La cuenta «" + name + "» no existe",
                "La cuenta «" + name + "» está archivada", "La cuenta «" + name + "» está repetida; escribe cuál es, por ejemplo «" + example + "»"));
    }

    /** Admite «Categoría > Subcategoría» para distinguir subcategorías con el mismo nombre. */
    private UUID category(String kind, String name) {
        if (name == null) {
            throw new ValidationException("category", "Falta la categoría");
        }
        String key = Stream.of(name.split(">")).map(Texts::key).collect(Collectors.joining(">"));
        return single(categories.getOrDefault(kind + "|" + key, List.of()), CategoryInfo::archived, CategoryInfo::name, name, "category",
                new Reasons("La categoría «" + name + "» no existe en ese tipo de movimiento", "La categoría «" + name + "» está archivada",
                        "La categoría «" + name + "» está repetida; si es una subcategoría, escribe «Categoría > Subcategoría»")).id();
    }

    /** Por qué no sirve un nombre. Frases enteras: así se pueden traducir. */
    private record Reasons(String missing, String archived, String repeated) {
    }

    /** Si varias se llaman igual salvo por las tildes, vale la que está escrita igual. */
    private static <T> T single(List<T> found, Predicate<T> archived, Function<T, String> nameOf, String name, String field,
                                Reasons reasons) {
        if (found.isEmpty()) {
            throw new ValidationException(field, reasons.missing());
        }
        List<T> active = found.stream().filter(archived.negate()).toList();
        if (active.isEmpty()) {
            throw new ValidationException(field, reasons.archived());
        }
        List<T> exact = active.size() == 1 ? active : active.stream().filter(t -> nameOf.apply(t).equalsIgnoreCase(name)).toList();
        if (exact.size() != 1) {
            throw new ValidationException(field, reasons.repeated());
        }
        return exact.getFirst();
    }
}
