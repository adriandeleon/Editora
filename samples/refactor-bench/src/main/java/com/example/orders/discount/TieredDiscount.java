package com.example.orders.discount;

import com.example.orders.money.Money;

/** 10% off, or 15% from 500.00 up. */
public final class TieredDiscount extends PercentOff {

    private static final Money THRESHOLD = Money.ofCents(50_000);

    public TieredDiscount() {
        super(10);
    }

    @Override
    public Money off(Money subtotal) {
        return subtotal.compareTo(THRESHOLD) >= 0 ? subtotal.percent(15) : super.off(subtotal);
    }
}
