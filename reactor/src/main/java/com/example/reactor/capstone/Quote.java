package com.example.reactor.capstone;

/**
 * 报价结果。
 *
 * @param orderId 订单 ID
 * @param price 报价金额；降级时为 0
 * @param degraded 是否为降级结果（询价失败或超时）
 */
public record Quote(String orderId, long price, boolean degraded) {

    /**
     * 创建一条正常报价。
     *
     * @param orderId 订单 ID
     * @param price 报价金额
     * @return 正常报价
     */
    public static Quote priced(String orderId, long price) {
        return new Quote(orderId, price, false);
    }

    /**
     * 创建一条降级报价。
     *
     * @param orderId 订单 ID
     * @return 降级报价（金额为 0）
     */
    public static Quote fallback(String orderId) {
        return new Quote(orderId, 0L, true);
    }
}
