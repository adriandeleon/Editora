package com.example.orders.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.orders.discount.PercentOff;
import com.example.orders.money.Money;
import com.example.orders.tax.Region;
import org.junit.jupiter.api.Test;

class OrderTest {

    private static Order order(Region region) {
        return new Order(region)
                .add(new Line("BOOK", Money.ofCents(2_500), 2, 400))
                .add(new Line("LAMP", Money.ofCents(12_000), 1, 3_000));
    }

    @Test
    void subtotalSumsTheLines() {
        assertEquals(17_000, order(Region.NORTH).subtotal().cents());
    }

    @Test
    void taxFollowsTheRegion() {
        assertEquals(2_720, order(Region.NORTH).tax().cents());
        assertEquals(1_360, order(Region.BORDER).tax().cents());
    }

    @Test
    void discountComesOffBeforeTax() {
        Order o = order(Region.NORTH).discount(new PercentOff(10));
        assertEquals(15_300, o.discounted().cents());
        assertEquals(2_448, o.tax().cents());
    }

    @Test
    void totalAddsShipping() {
        assertEquals(17_000 + 2_720 + 900, order(Region.NORTH).total().cents());
    }

    @Test
    void bigOrdersShipFree() {
        assertFalse(order(Region.NORTH).shipsFree());
        Order big = order(Region.NORTH).add(new Line("DESK", Money.ofCents(90_000), 1, 20_000));
        assertTrue(big.shipsFree());
    }
}
