package org.jeecg.modules.order.constant;

/** 订单状态常量（基座） */
public final class OrderStatus {
    public static final String CREATED = "CREATED";
    public static final String PAID = "PAID";
    public static final String SHIPPED = "SHIPPED";
    public static final String COMPLETED = "COMPLETED";
    public static final String CANCELLED = "CANCELLED";
    public static final String TIMEOUT = "TIMEOUT";

    private OrderStatus() {}

    // TODO Day3: 实现 canTransition(from, to) 与 isTerminal(status)，禁止非法状态流转
}
