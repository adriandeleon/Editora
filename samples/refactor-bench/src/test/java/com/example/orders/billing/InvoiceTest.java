package com.example.orders.billing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import com.example.orders.discount.FixedOff;
import com.example.orders.money.Money;
import com.example.orders.order.Line;
import com.example.orders.order.Order;
import com.example.orders.tax.Region;
import org.junit.jupiter.api.Test;

class InvoiceTest {

    @Test
    void rowsListLinesThenTotals() {
        Order o = new Order(Region.BORDER)
                .add(new Line("PEN", Money.ofCents(150), 4, 20))
                .discount(new FixedOff(Money.ofCents(100)));
        List<String> rows = new Invoice(o).rows();
        assertEquals(6, rows.size());
        assertTrue(rows.get(0).startsWith("PEN x4"));
        assertTrue(rows.get(3).startsWith("Tax 8%"));
        assertEquals(o.total().cents(), 500 + 40 + 1_500);
    }

    @Test
    void receiptShowsTheChange() {
        Order o = new Order(Region.NORTH).add(new Line("PEN", Money.ofCents(1_000), 1, 20));
        assertTrue(Receipt.print(o, Money.ofCents(5_000)).endsWith("(2940c)"));
    }
}
