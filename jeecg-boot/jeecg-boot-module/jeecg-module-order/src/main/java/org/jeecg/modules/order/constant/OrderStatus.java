package org.jeecg.modules.order.constant;

public final class OrderStatus {
    public static final String CREATED = "CREATED";
    public static final String PAID = "PAID";
    public static final String SHIPPED = "SHIPPED";
    public static final String COMPLETED = "COMPLETED";
    public static final String CANCELLED = "CANCELLED";
    public static final String TIMEOUT = "TIMEOUT";
    public static final String REFUNDING = "REFUNDING";
    public static final String REFUNDED = "REFUNDED";

    private OrderStatus() {}

    public static boolean canTransition(String from, String to) {
        if (from == null || to == null || from.equals(to)) return false;
        return switch (from) {
            case CREATED -> PAID.equals(to) || CANCELLED.equals(to) || TIMEOUT.equals(to);
            case PAID -> SHIPPED.equals(to) || CANCELLED.equals(to) || REFUNDING.equals(to);
            case SHIPPED -> COMPLETED.equals(to) || REFUNDING.equals(to);
            case COMPLETED -> REFUNDING.equals(to);
            case REFUNDING -> REFUNDED.equals(to) || PAID.equals(to) || SHIPPED.equals(to) || COMPLETED.equals(to);
            default -> false;
        };
    }

    public static boolean isTerminal(String status) {
        return COMPLETED.equals(status) || CANCELLED.equals(status) || TIMEOUT.equals(status)
                || REFUNDED.equals(status);
    }

    public static boolean canRefund(String status) {
        return PAID.equals(status) || SHIPPED.equals(status) || COMPLETED.equals(status);
    }
}
