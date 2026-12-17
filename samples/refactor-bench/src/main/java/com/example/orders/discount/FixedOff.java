package com.example.orders.discount;

import com.example.orders.money.Money;

public final class FixedOff implements Discount {

    private final Money amount;

    public FixedOff(Money amount) {
        this.amount = amount;
    }

    @Override
    public Money off(Money subtotal) {
        return amount.compareTo(subtotal) > 0 ? subtotal : amount;
    }

    @Override
    public String label() {
        return amount + " off";
    }
}
