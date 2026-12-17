package com.example.orders.order;

import java.util.ArrayList;
import java.util.List;

import com.example.orders.discount.Discount;
import com.example.orders.discount.NoDiscount;
import com.example.orders.money.Money;
import com.example.orders.ship.Shipping;
import com.example.orders.tax.Region;
import com.example.orders.tax.TaxTable;

/** An order: its lines, where it ships and the discount it gets. */
public final class Order {

    private final List<Line> lines = new ArrayList<>();
    private final Region region;
    private Discount discount = NoDiscount.INSTANCE;

    public Order(Region region) {
        this.region = region;
    }

    public Order add(Line line) {
        lines.add(line);
        return this;
    }

    public Order discount(Discount discount) {
        this.discount = discount;
        return this;
    }

    public List<Line> lines() {
        return List.copyOf(lines);
    }

    public Region region() {
        return region;
    }

    public Discount discount() {
        return discount;
    }

    public Money subtotal() {
        Money sum = Money.ZERO;
        for (Line line : lines) {
            sum = sum.plus(line.total());
        }
        return sum;
    }

    public Money discounted() {
        return subtotal().minus(discount.off(subtotal()));
    }

    public Money tax() {
        return discounted().percent(TaxTable.rateFor(region));
    }

    public int grams() {
        return lines.stream().mapToInt(l -> l.grams() * l.quantity()).sum();
    }

    public Money shipping() {
        return Shipping.cost(grams(), region);
    }

    public Money total() {
        return discounted().plus(tax()).plus(shipping());
    }

    /** Whether the order is big enough to ship free: a total of 1000.00 or more before shipping. */
    public boolean shipsFree() {
        return discounted().plus(tax()).cents() >= 100_000;
    }
}
