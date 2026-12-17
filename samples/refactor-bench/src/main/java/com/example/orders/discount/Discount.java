package com.example.orders.discount;

import com.example.orders.money.Money;

/** Takes something off an order's subtotal. */
public interface Discount {

    /** What is taken off {@code subtotal}; never more than it. */
    Money off(Money subtotal);

    /** How the receipt names it. */
    String label();
}
