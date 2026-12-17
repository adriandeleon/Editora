package com.example.orders.promo;

/** The banner's text for a seasonal sale; the order's own discount is set elsewhere. */
public final class BannerDiscount implements Discount {

    private final String season;

    public BannerDiscount(String season) {
        this.season = season;
    }

    @Override
    public String headline() {
        return season + " sale!";
    }
}
