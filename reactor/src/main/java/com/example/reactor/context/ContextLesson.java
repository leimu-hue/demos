package com.example.reactor.context;

import com.example.reactor.support.DemoLog;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.util.context.Context;

/**
 * 第 7 课：Reactor Context。
 *
 * <p>Context 是不可变的键值视图，随订阅从下游向上游传播；contextWrite 只对它上游的算子可见。
 * 与 ThreadLocal 不同，它能跨线程切换保留下来。
 */
public final class ContextLesson {

    private ContextLesson() {
    }

    /**
     * 运行第 7 课演示。
     */
    public static void run() {
        DemoLog.section("7.1 Context 向上游传播：flatMap 内部的 deferContextual 也能读到");
        Flux.range(1, 3)
            .flatMap(orderId -> Mono.deferContextual(context -> Mono.just(
                "order-" + orderId
                    + " / user=" + context.get("user")
                    + " / traceId=" + context.get("traceId"))))
            .contextWrite(context -> context
                .put("traceId", "trace-001")
                .put("user", "alice"))
            .subscribe(v -> DemoLog.signal("context", v));

        DemoLog.section("7.2 contextWrite 只影响上游：下游的 flatMap 看不到写入的 user");
        Mono.deferContextual(context ->
                Mono.just("上游 deferContextual 看到 user=" + context.getOrDefault("user", "无")))
            .contextWrite(Context.of("user", "alice"))
            .flatMap(value -> Mono.deferContextual(context ->
                Mono.just(value + "；下游 flatMap 看到 user=" + context.getOrDefault("user", "无"))))
            .subscribe(v -> DemoLog.signal("传播边界", v));

        DemoLog.section("7.3 多次 contextWrite 会按从下游到上游的顺序合并");
        Mono.deferContextual(context ->
                Mono.just("user=" + context.get("user") + ", traceId=" + context.get("traceId")))
            .contextWrite(context -> context.put("traceId", "trace-002"))
            .contextWrite(Context.of("user", "alice"))
            .subscribe(v -> DemoLog.signal("合并", v));
    }
}
