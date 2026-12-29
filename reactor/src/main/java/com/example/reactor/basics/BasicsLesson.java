package com.example.reactor.basics;

import com.example.reactor.support.DemoLog;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * 第 1 课：Flux、Mono、惰性与冷发布者。
 *
 * <p>核心结论：Flux 表示 0..N 个元素，Mono 表示 0..1 个元素；发布者被创建时不会执行任何逻辑，
 * 只有订阅（subscribe）才会触发；冷流的每个订阅者都会从头收到一份独立的数据序列。
 */
public final class BasicsLesson {

    private BasicsLesson() {
    }

    /**
     * 运行第 1 课演示。
     */
    public static void run() {
        DemoLog.section("1.1 Flux：0..N 个元素（.log() 打印信号，便于观察 request/onNext/onComplete）");
        Flux.just("read", "learn", "practice")
            .log("basics")
            .subscribe(v -> DemoLog.signal("Flux", v));

        DemoLog.section("1.2 Mono：0..1 个元素");
        Mono.just("one-result").subscribe(v -> DemoLog.signal("Mono.just", v));
        Mono.<String>empty().subscribe(
            v -> DemoLog.signal("Mono.empty", v),
            err -> DemoLog.signal("Mono.empty onError", err.getMessage()),
            () -> DemoLog.line("[Mono.empty] onComplete（没有元素，但正常结束）"));

        DemoLog.section("1.3 不订阅什么都不会发生；冷流每个订阅者都从头收到");
        AtomicInteger created = new AtomicInteger();
        Flux<Integer> cold = Flux.defer(() -> {
            created.incrementAndGet();
            return Flux.range(1, 3);
        });

        DemoLog.line("刚创建 cold 时 created=" + created.get());
        cold.subscribe(v -> DemoLog.signal("订阅者A", v));
        cold.subscribe(v -> DemoLog.signal("订阅者B", v));
        DemoLog.line("两次订阅后 created=" + created.get());

        DemoLog.section("1.4 常见创建方式：fromIterable / generate / fromCallable");
        Flux.fromIterable(List.of("a", "b", "c"))
            .subscribe(v -> DemoLog.signal("fromIterable", v));

        Flux.<String, Integer>generate(() -> 0, (state, sink) -> {
            int next = state + 1;
            sink.next("tick-" + next);
            if (next == 3) {
                sink.complete();
            }
            return next;
        }).subscribe(v -> DemoLog.signal("generate", v));

        Mono.fromCallable(() -> "只在订阅时计算的值")
            .subscribe(v -> DemoLog.signal("fromCallable", v));
    }
}
