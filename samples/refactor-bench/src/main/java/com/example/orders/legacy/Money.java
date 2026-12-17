package com.example.orders.legacy;

/** The old amount type, in dollars as a double. Kept for the import of old orders; do not use in new code. */
public final class Money {

    private final double amount;

    public Money(double amount) {
        this.amount = amount;
    }

    public double amount() {
        return amount;
    }

    public com.example.orders.money.Money toCents() {
        return com.example.orders.money.Money.ofCents(Math.round(amount * 100));
    }
}
