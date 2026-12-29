package com.example.reactor.capstone;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

/**
 * 综合练习：把订单 ID 流异步映射为报价流。
 *
 * <p>组合了 {@code flatMap} 并发、{@code timeout} 超时、{@code retryWhen} 重试、
 * {@code onErrorResume} 降级以及 {@code Mono.defer} 延迟执行。单个订单失败不会中断整个流。
 */
public final class QuotePipeline {

    private static final int MAX_RETRIES = 1;

    private final Function<String, Mono<Long>> priceLookup;
    private final Duration timeout;

    /**
     * 创建报价流水线。
     *
     * @param priceLookup 远程询价函数，入参为订单 ID，不能为空
     * @param timeout 单次询价超时时间，必须为正数
     */
    public QuotePipeline(Function<String, Mono<Long>> priceLookup, Duration timeout) {
        this.priceLookup = Objects.requireNonNull(priceLookup, "priceLookup must not be null");
        this.timeout = Objects.requireNonNull(timeout, "timeout must not be null");
        if (timeout.isZero() || timeout.isNegative()) {
            throw new IllegalArgumentException("timeout must be positive");
        }
    }

    /**
     * 并发地为订单流询价，结果顺序不保证；失败或超时的订单产出降级报价。
     *
     * @param orderIds 订单 ID 列表，不能为 null，元素不能为空白
     * @param concurrency 最大并发询价数，必须大于 0
     * @return 每个订单恰好对应一条报价的流
     */
    public Flux<Quote> quoteAll(List<String> orderIds, int concurrency) {
        if (orderIds == null) {
            throw new IllegalArgumentException("orderIds must not be null");
        }
        if (concurrency <= 0) {
            throw new IllegalArgumentException("concurrency must be positive");
        }
        for (String orderId : orderIds) {
            requireValidOrderId(orderId);
        }
        if (orderIds.isEmpty()) {
            return Flux.empty();
        }
        return Flux.fromIterable(orderIds)
            .flatMap(this::quoteOne, concurrency);
    }

    /**
     * 为单个订单询价：延迟执行远端调用，单次超时控制，最多重试一次，最终失败时降级。
     *
     * @param orderId 订单 ID，不能为空白
     * @return 正常报价或降级报价；订单 ID 非法时同步抛出异常
     */
    public Mono<Quote> quoteOne(String orderId) {
        requireValidOrderId(orderId);
        return Mono.defer(() -> priceLookup.apply(orderId))
            .timeout(timeout)
            .retryWhen(Retry.max(MAX_RETRIES))
            .map(price -> Quote.priced(orderId, price))
            .onErrorResume(error -> Mono.just(Quote.fallback(orderId)));
    }

    private static void requireValidOrderId(String orderId) {
        if (orderId == null || orderId.isBlank()) {
            throw new IllegalArgumentException("orderId must not be blank");
        }
    }
}
