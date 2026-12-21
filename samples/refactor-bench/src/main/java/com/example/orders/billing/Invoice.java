package com.example.orders.billing;

import java.util.ArrayList;
import java.util.List;

import com.example.orders.money.Money;
import com.example.orders.order.Line;
import com.example.orders.order.Order;
import com.example.orders.tax.TaxTable;

/** The printed invoice of an order: one row per line, then the totals. */
public final class Invoice {

    private final Order order;

    public Invoice(Order order) {
        this.order = order;
    }

    public List<String> rows() {
        List<String> rows = new ArrayList<>();
        for (Line line : order.lines()) {
            rows.add(row(line.sku() + " x" + line.quantity(), line.total()));
        }
        rows.add(row("Subtotal", order.subtotal()));
        if (!order.discount().label().isEmpty()) {
            rows.add(row(order.discount().label(), order.subtotal().minus(order.discounted())));
        }
        rows.add(taxLine());
        rows.add(row("Shipping", order.shipping()));
        rows.add(row("Total", order.total()));
        return rows;
    }

    String taxLine() {
        return row("Tax " + TaxTable.rateFor(order.region()) + "%", order.tax());
    }

    static String row(String label, Money amount) {
        String cents = Long.toString(amount.cents());
        return String.format("%-20s %10s", label, amount) + (cents.length() > 9 ? " *" : "");
    }
}
