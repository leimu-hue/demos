package com.example.reactor.schedulers;

import com.example.reactor.support.DemoLog;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * 第 3 课：线程与调度器。
 *
 * <p>核心结论：subscribeOn 决定上游“在哪里被订阅/执行”，publishOn 决定它下游的算子“在哪里继续执行”；
 * 遗留的阻塞代码只能放到 Schedulers.boundedElastic()，不要占用 parallel()。
 */
public final class SchedulersLesson {

    private SchedulersLesson() {
    }

    /**
     * 运行第 3 课演示。
     *
     * <p>演示在 main 边界用 block()/blockLast() 等待结果；真实业务链路应把阻塞留在最外层。
     */
    public static void run() {
        DemoLog.section("3.1 默认：整条链路都在订阅线程上执行");
        Flux.just("A")
            .map(v -> tag("处理", v))
            .doOnNext(v -> DemoLog.signal("默认", v))
            .blockLast();

        DemoLog.section("3.2 subscribeOn 影响上游；publishOn 影响下游");
        Flux.just("A")
            .map(v -> "1-上游@" + Thread.currentThread().getName())
            .subscribeOn(Schedulers.boundedElastic())
            .map(stage -> stage + " -> 2-下游@" + Thread.currentThread().getName())
            .publishOn(Schedulers.parallel())
            .map(stage -> stage + " -> 3-并行@" + Thread.currentThread().getName())
            .doOnNext(v -> DemoLog.signal("组合", v))
            .blockLast();

        DemoLog.section("3.3 包装阻塞调用：Mono.fromCallable + subscribeOn(boundedElastic)");
        Mono.fromCallable(() -> blockingLookup("user-42"))
            .subscribeOn(Schedulers.boundedElastic())
            .doOnNext(v -> DemoLog.signal("boundedElastic", tag("结果", v)))
            .block();

        DemoLog.section("3.4 flatMap + boundedElastic：让多个阻塞调用并发执行");
        Flux.range(1, 3)
            .flatMap(n -> Mono.fromCallable(() -> blockingLookup("task-" + n))
                .subscribeOn(Schedulers.boundedElastic()))
            .doOnNext(v -> DemoLog.signal("并发", tag("完成", v)))
            .blockLast();
    }

    private static String tag(String stage, String value) {
        return stage + "=" + value + " @" + Thread.currentThread().getName();
    }

    private static String blockingLookup(String key) throws InterruptedException {
        Thread.sleep(50);
        return key + " -> result";
    }
}
