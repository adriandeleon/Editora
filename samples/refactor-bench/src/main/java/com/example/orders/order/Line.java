package com.example.orders.order;

import com.example.orders.money.Money;

/** One line of an order. */
public record Line(String sku, Money unitPrice, int quantity, int grams) {

    public Money total() {
        return unitPrice.times(quantity);
    }
}
