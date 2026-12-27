package com.finanzas.installments.domain;

/** Cómo empiezan las claves de los movimientos que crea este módulo: así se reconocen si alguien intenta restaurarlos. */
public final class PaymentKeys {

    public static final String PREFIX = "installment-";
    /** El pago de UNA cuota. */
    public static final String PAYMENT = PREFIX + "payment:";
    /** El interés de un pago así: lleva el id de ese pago. */
    public static final String INTEREST = PREFIX + "interest:";
    /** El interés que el banco cargó a la tarjeta. */
    public static final String CHARGE = PREFIX + "charge:";

    private PaymentKeys() {
    }
}
