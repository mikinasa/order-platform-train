package org.jeecg.modules.order.constant;

public final class OrderStatus {
    public static final String CREATED = "CREATED";
    public static final String PAID = "PAID";
    public static final String SHIPPED = "SHIPPED";
    public static final String COMPLETED = "COMPLETED";
    public static final String CANCELLED = "CANCELLED";
    public static final String TIMEOUT = "TIMEOUT";

    private OrderStatus() {}

    public static boolean canTransition(String from, String to) {
        if (from == null || to == null || from.equals(to)) return false;
        return switch (from) {
            case CREATED -> PAID.equals(to) || CANCELLED.equals(to) || TIMEOUT.equals(to);
            case PAID -> SHIPPED.equals(to) || CANCELLED.equals(to);
            case SHIPPED -> COMPLETED.equals(to);
            default -> false;
        };
    }

    public static boolean isTerminal(String status) {
        return COMPLETED.equals(status) || CANCELLED.equals(status) || TIMEOUT.equals(status);
    }
}
