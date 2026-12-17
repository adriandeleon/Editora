package com.example.orders.tax;

/** The sales tax rate of each region, in percent. */
public final class TaxTable {

    private TaxTable() {}

    public static int rateFor(Region region) {
        return switch (region) {
            case NORTH -> 16;
            case SOUTH -> 16;
            case BORDER -> 8;
        };
    }
}
