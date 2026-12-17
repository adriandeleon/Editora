package com.example.orders.loyalty;

import com.example.orders.discount.Discount;
import com.example.orders.money.Money;

/** One cent off per loyalty point, up to half the subtotal. */
public final class LoyaltyDiscount implements Discount {

    private final int points;

    public LoyaltyDiscount(int points) {
        this.points = points;
    }

    @Override
    public Money off(Money subtotal) {
        Money half = subtotal.percent(50);
        Money byPoints = Money.ofCents(points);
        return byPoints.compareTo(half) > 0 ? half : byPoints;
    }

    @Override
    public String label() {
        return points + " points";
    }
}
