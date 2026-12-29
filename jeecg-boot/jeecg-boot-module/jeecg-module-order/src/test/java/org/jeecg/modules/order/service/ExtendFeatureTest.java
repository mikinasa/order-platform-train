package org.jeecg.modules.order.service;

import org.jeecg.modules.order.constant.OrderStatus;
import org.jeecg.modules.order.entity.OrdCoupon;
import org.jeecg.modules.order.support.OrderAuditService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class ExtendFeatureTest {

    @Test
    void refundStateMachine() {
        assertTrue(OrderStatus.canTransition(OrderStatus.PAID, OrderStatus.REFUNDING));
        assertTrue(OrderStatus.canTransition(OrderStatus.SHIPPED, OrderStatus.REFUNDING));
        assertTrue(OrderStatus.canTransition(OrderStatus.COMPLETED, OrderStatus.REFUNDING));
        assertTrue(OrderStatus.canTransition(OrderStatus.REFUNDING, OrderStatus.REFUNDED));
        assertTrue(OrderStatus.canTransition(OrderStatus.REFUNDING, OrderStatus.PAID));
        assertFalse(OrderStatus.canTransition(OrderStatus.CREATED, OrderStatus.REFUNDING));
        assertFalse(OrderStatus.canTransition(OrderStatus.CANCELLED, OrderStatus.REFUNDING));
        assertTrue(OrderStatus.isTerminal(OrderStatus.REFUNDED));
        assertTrue(OrderStatus.canRefund(OrderStatus.PAID));
        assertFalse(OrderStatus.canRefund(OrderStatus.CREATED));
    }

    @Test
    void couponFixedDiscount() {
        OrdCoupon coupon = new OrdCoupon();
        coupon.setType("FIXED").setMinAmount(new BigDecimal("100.00"))
                .setDiscountAmount(new BigDecimal("20.00"));
        assertEquals(0, OrdCouponService.calcDiscount(coupon, new BigDecimal("99.99")).compareTo(BigDecimal.ZERO));
        assertEquals(0, OrdCouponService.calcDiscount(coupon, new BigDecimal("199.00")).compareTo(new BigDecimal("20.00")));
    }

    @Test
    void couponPercentWithCap() {
        OrdCoupon coupon = new OrdCoupon();
        coupon.setType("PERCENT").setMinAmount(new BigDecimal("90.00"))
                .setDiscountRate(new BigDecimal("0.900")).setMaxDiscount(new BigDecimal("50.00"));
        assertEquals(0, OrdCouponService.calcDiscount(coupon, new BigDecimal("100.00")).compareTo(new BigDecimal("10.00")));
        assertEquals(0, OrdCouponService.calcDiscount(coupon, new BigDecimal("1000.00")).compareTo(new BigDecimal("50.00")));
    }

    @Test
    void auditMaskPhone() {
        assertEquals("138****8000", OrderAuditService.maskPhone("13800138000"));
        assertNull(OrderAuditService.maskPhone(null));
    }
}
