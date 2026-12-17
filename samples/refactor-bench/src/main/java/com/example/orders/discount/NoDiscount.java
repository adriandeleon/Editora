package com.example.orders.discount;

import com.example.orders.money.Money;

public enum NoDiscount implements Discount {
    INSTANCE;

    @Override
    public Money off(Money subtotal) {
        return Money.ZERO;
    }

    @Override
    public String label() {
        return "";
    }
}
