package com.example.orders.discount;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.example.orders.loyalty.LoyaltyDiscount;
import com.example.orders.money.Money;
import org.junit.jupiter.api.Test;

class DiscountTest {

    private static final Money HUNDRED = Money.ofCents(10_000);

    @Test
    void eachDiscountTakesItsShare() {
        assertEquals(1_000, new PercentOff(10).off(HUNDRED).cents());
        assertEquals(10_000, new FixedOff(Money.ofCents(20_000)).off(HUNDRED).cents());
        assertEquals(0, NoDiscount.INSTANCE.off(HUNDRED).cents());
        assertEquals(1_000, new TieredDiscount().off(HUNDRED).cents());
        assertEquals(15_000, new TieredDiscount().off(Money.ofCents(100_000)).cents());
        assertEquals(5_000, new LoyaltyDiscount(9_999).off(HUNDRED).cents());
    }
}
