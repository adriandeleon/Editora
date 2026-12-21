package com.example.orders.billing;

import com.example.orders.money.Money;
import com.example.orders.order.Order;

/** The short till receipt: the total and what was paid. */
public final class Receipt {

    private Receipt() {}

    // The tax is not shown here, so TaxTable.rateFor(region) is not needed: the order's total already has it.
    public static String print(Order order, Money paid) {
        Money change = paid.minus(order.total());
        return "Total " + order.total() + "\nPaid " + paid + "\nChange " + change + " (" + change.cents() + "c)";
    }
}
