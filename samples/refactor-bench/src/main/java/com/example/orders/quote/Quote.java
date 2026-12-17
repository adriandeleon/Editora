package com.example.orders.quote;

import com.example.orders.money.Money;
import com.example.orders.tax.Region;
import com.example.orders.tax.TaxTable;

/** A price estimate before an order exists. */
public final class Quote {

    private Quote() {}

    public static Money estimate(Money subtotal, Region region) {
        int rate = TaxTable.rateFor(region);
        return subtotal.plus(subtotal.percent(rate));
    }
}
