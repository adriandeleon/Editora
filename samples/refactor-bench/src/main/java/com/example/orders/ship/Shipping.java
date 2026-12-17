package com.example.orders.ship;

import java.util.ArrayList;
import java.util.List;

import com.example.orders.money.Money;
import com.example.orders.tax.Region;

/** Splits an order's weight into parcels and prices them. */
public final class Shipping {

    static final int MAX_GRAMS = 5_000;

    private Shipping() {}

    public static List<Parcel> parcels(int grams, Region region) {
        List<Parcel> parcels = new ArrayList<>();
        int left = grams;
        while (left > 0) {
            int weight = Math.min(left, MAX_GRAMS);
            parcels.add(new Parcel(weight, ShippingTable.rateFor(region)));
            left -= weight;
        }
        return parcels;
    }

    public static Money cost(int grams, Region region) {
        long total = 0;
        for (Parcel p : parcels(grams, region)) {
            total += p.cents();
        }
        return Money.ofCents(total);
    }
}
