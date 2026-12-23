package com.finanzas.shared.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.Objects;

/**
 * Dinero exacto: monto + moneda. Nunca double.
 * Redondea HALF_UP a los decimales de la moneda (2 para PEN y USD, 0 para JPY).
 */
public record Money(BigDecimal amount, Currency currency) {

    /** Redondear un número con un exponente enorme (1E100000000) construye uno de cien millones de cifras. */
    private static final int MAX_SCALE = 1000;

    public Money {
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(currency, "currency");
        int digits = currency.getDefaultFractionDigits();
        if (digits < 0) {
            throw new IllegalArgumentException("Moneda sin decimales definidos: " + currency);
        }
        if (Math.abs((long) amount.scale()) > MAX_SCALE) {
            throw new ValidationException("amount", "El monto no es válido");
        }
        amount = amount.setScale(digits, RoundingMode.HALF_UP);
    }

    public static Money of(String amount, String currencyCode) {
        return new Money(new BigDecimal(amount), Currency.getInstance(currencyCode));
    }

    public static Money zero(Currency currency) {
        return new Money(BigDecimal.ZERO, currency);
    }

    public Money plus(Money other) {
        requireSameCurrency(other);
        return new Money(amount.add(other.amount), currency);
    }

    public Money minus(Money other) {
        requireSameCurrency(other);
        return new Money(amount.subtract(other.amount), currency);
    }

    public Money negate() {
        return new Money(amount.negate(), currency);
    }

    public Money times(BigDecimal factor) {
        return new Money(amount.multiply(factor), currency);
    }

    /**
     * Convierte a otra moneda: {@code rate} son unidades de la moneda destino por 1 unidad de esta (3.74 = 3.74 PEN por
     * 1 USD). Redondea UNA sola vez, al final, a los decimales de la moneda destino (HALF_UP).
     */
    public Money convertTo(Currency target, BigDecimal rate) {
        return new Money(amount.multiply(rate), target);
    }

    public boolean isPositive() {
        return amount.signum() > 0;
    }

    public boolean isNegative() {
        return amount.signum() < 0;
    }

    public boolean isZero() {
        return amount.signum() == 0;
    }

    /**
     * Reparte el monto en partes iguales; la ÚLTIMA absorbe el resto de redondeo.
     * Ejemplo: 3400.00 en 6 -> 566.67 x 5 y 566.65. La suma siempre iguala el monto original.
     */
    public List<Money> splitInto(int parts) {
        if (parts <= 0) {
            throw new IllegalArgumentException("parts debe ser mayor que cero");
        }
        BigDecimal base = amount.divide(BigDecimal.valueOf(parts), currency.getDefaultFractionDigits(), RoundingMode.HALF_UP);
        List<Money> result = new ArrayList<>(parts);
        Money accumulated = zero(currency);
        for (int i = 1; i < parts; i++) {
            Money part = new Money(base, currency);
            result.add(part);
            accumulated = accumulated.plus(part);
        }
        result.add(this.minus(accumulated));
        return List.copyOf(result);
    }

    private void requireSameCurrency(Money other) {
        if (!currency.equals(other.currency)) {
            throw new IllegalArgumentException("Monedas distintas: " + currency + " y " + other.currency);
        }
    }
}
