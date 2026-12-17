package com.example.orders.ship;

/** One parcel of an order: its weight and the postage printed on it. */
public record Parcel(int grams, int postage) {

    /** The postage in cents, as the carrier's label prints it. */
    public int cents() {
        return postage;
    }
}
