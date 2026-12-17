package com.example.orders.discount;

import com.example.orders.money.Money;

public class PercentOff implements Discount {

    private final int percent;

    public PercentOff(int percent) {
        this.percent = percent;
    }

    @Override
    public Money off(Money subtotal) {
        return subtotal.percent(percent);
    }

    @Override
    public String label() {
        return percent + "% off";
    }
}
