package com.example.reactor.capstone;

import com.example.reactor.support.DemoLog;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import reactor.core.publisher.Mono;

/**
 * 第 8 课：综合演示。
 *
 * <p>模拟四条订单的并发询价：A 正常返回，B 首次失败后重试成功，C 超时后降级，D 不存在重试后降级。
 */
public final class CapstoneLesson {

    private CapstoneLesson() {
    }

    /**
     * 运行第 8 课演示。
     */
    public static void run() {
        DemoLog.section("8 综合：可重试、可超时、可降级的异步报价流水线");
        AtomicInteger flakyAttempts = new AtomicInteger();

        Function<String, Mono<Long>> priceLookup = orderId -> switch (orderId) {
            case "A-100" -> Mono.just(199L);
            case "B-200" -> Mono.defer(() -> {
                int attempt = flakyAttempts.incrementAndGet();
                return attempt == 1
                    ? Mono.error(new IllegalStateException("临时网络错误"))
                    : Mono.just(299L).delayElement(Duration.ofMillis(60));
            });
            case "C-300" -> Mono.delay(Duration.ofSeconds(5)).thenReturn(999L);
            default -> Mono.error(new IllegalStateException("订单不存在: " + orderId));
        };

        QuotePipeline pipeline = new QuotePipeline(priceLookup, Duration.ofMillis(150));

        // 演示在 main 边界等待异步流水线结束；WebFlux 等场景应把 Flux/Mono 直接返回给框架。
        List<Quote> quotes = pipeline.quoteAll(List.of("A-100", "B-200", "C-300", "D-404"), 3)
            .doOnNext(quote -> DemoLog.signal("报价", quote))
            .collectList()
            .block();

        int total = quotes == null ? 0 : quotes.size();
        long degraded = quotes == null ? 0 : quotes.stream().filter(Quote::degraded).count();
        DemoLog.line("完成 " + total + " 条报价，其中降级 " + degraded + " 条；B-200 实际尝试 "
            + flakyAttempts.get() + " 次");
    }
}
