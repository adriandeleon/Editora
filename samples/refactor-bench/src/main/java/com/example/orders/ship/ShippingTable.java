package com.example.orders.ship;

import com.example.orders.tax.Region;

/** The shipping rate of each region, in cents per parcel. */
public final class ShippingTable {

    private ShippingTable() {}

    public static int rateFor(Region region) {
        return switch (region) {
            case NORTH, SOUTH -> 900;
            case BORDER -> 1500;
        };
    }
}
