package com.finanzas.installments.domain;

import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.ValidationException;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.List;

/**
 * Reparte el capital en cuotas mensuales. La suma del capital de las cuotas siempre es el capital del plan: la última
 * absorbe el redondeo.
 */
public final class ScheduleGenerator {

    /** Lo que se paga en una cuota ({@code total}) y cuánto de eso es capital; el resto es interés. */
    public record Share(Money total, Money principal) {
    }

    private ScheduleGenerator() {
    }

    /** @param annualRate tasa efectiva anual (0.24 = 24 %), o null si no hay interés */
    public static List<Share> generate(Money principal, int count, BigDecimal annualRate) {
        List<Share> shares = annualRate == null || annualRate.signum() == 0
                ? principal.splitInto(count).stream().map(part -> new Share(part, part)).toList()
                : fixedPayment(principal, count, annualRate);
        if (shares.stream().anyMatch(share -> !share.principal().isPositive())) {
            throw new ValidationException("installmentsCount", "Son demasiadas cuotas para ese monto");
        }
        return shares;
    }

    /** Cuota fija: P·i / (1 − (1+i)^−n), con la tasa mensual equivalente i = (1 + TEA)^(1/12) − 1. */
    private static List<Share> fixedPayment(Money principal, int count, BigDecimal annualRate) {
        BigDecimal i = BigDecimal.valueOf(Math.expm1(Math.log1p(annualRate.doubleValue()) / 12));
        BigDecimal growth = BigDecimal.ONE.add(i).pow(count, MathContext.DECIMAL128);
        BigDecimal factor = i.multiply(growth).divide(growth.subtract(BigDecimal.ONE), MathContext.DECIMAL128);
        Money payment = principal.times(factor);
        List<Share> shares = new ArrayList<>(count);
        Money balance = principal;
        for (int number = 1; number <= count; number++) {
            Money interest = balance.times(i);
            Money part = number == count ? balance : payment.minus(interest);
            shares.add(new Share(part.plus(interest), part));
            balance = balance.minus(part);
        }
        return shares;
    }
}
