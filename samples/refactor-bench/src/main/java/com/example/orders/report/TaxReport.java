package com.example.orders.report;

import static com.example.orders.tax.TaxTable.rateFor;

import java.util.List;

import com.example.orders.money.Money;
import com.example.orders.order.Order;
import com.example.orders.tax.Region;

/** The tax collected per region, for the accountant. */
public final class TaxReport {

    private TaxReport() {}

    public static String summary(List<Order> orders) {
        StringBuilder sb = new StringBuilder();
        for (Region region : Region.values()) {
            Money collected = Money.ZERO;
            for (Order order : orders) {
                if (order.region() == region) {
                    collected = collected.plus(order.tax());
                }
            }
            sb.append(region).append(" at ").append(rateFor(region)).append("%: ").append(collected.cents()).append('\n');
        }
        return sb.toString();
    }
}
