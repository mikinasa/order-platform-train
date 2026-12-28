package org.jeecg.modules.order.constant;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OrderStatusTest {

    @Test
    void legalTransitions() {
        assertTrue(OrderStatus.canTransition(OrderStatus.CREATED, OrderStatus.PAID));
        assertTrue(OrderStatus.canTransition(OrderStatus.CREATED, OrderStatus.CANCELLED));
        assertTrue(OrderStatus.canTransition(OrderStatus.CREATED, OrderStatus.TIMEOUT));
        assertTrue(OrderStatus.canTransition(OrderStatus.PAID, OrderStatus.SHIPPED));
        assertTrue(OrderStatus.canTransition(OrderStatus.PAID, OrderStatus.CANCELLED));
        assertTrue(OrderStatus.canTransition(OrderStatus.SHIPPED, OrderStatus.COMPLETED));
    }

    @Test
    void illegalTransitions() {
        assertFalse(OrderStatus.canTransition(OrderStatus.CREATED, OrderStatus.COMPLETED));
        assertFalse(OrderStatus.canTransition(OrderStatus.CREATED, OrderStatus.CREATED));
        assertFalse(OrderStatus.canTransition(OrderStatus.COMPLETED, OrderStatus.PAID));
        assertFalse(OrderStatus.canTransition(OrderStatus.CANCELLED, OrderStatus.PAID));
        assertFalse(OrderStatus.canTransition(null, OrderStatus.PAID));
    }

    @Test
    void terminalStatuses() {
        assertTrue(OrderStatus.isTerminal(OrderStatus.COMPLETED));
        assertTrue(OrderStatus.isTerminal(OrderStatus.CANCELLED));
        assertTrue(OrderStatus.isTerminal(OrderStatus.TIMEOUT));
        assertFalse(OrderStatus.isTerminal(OrderStatus.CREATED));
        assertFalse(OrderStatus.isTerminal(OrderStatus.PAID));
    }
}
