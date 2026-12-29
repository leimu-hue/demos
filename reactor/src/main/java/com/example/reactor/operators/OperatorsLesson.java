package com.example.reactor.operators;

import com.example.reactor.support.DemoLog;
import java.time.Duration;
import java.util.List;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * 第 2 课：最常用算子与组合方式。
 *
 * <p>重点区分 flatMap（并发、不保证顺序）、concatMap（排队、保序）和 switchMap（只保留最新内部流）。
 */
public final class OperatorsLesson {

    private static final List<Integer> SAMPLE = List.of(1, 2, 3);

    private OperatorsLesson() {
    }

    /**
     * 运行第 2 课演示。
     *
     * <p>演示在 main 末尾用 block() 等待异步结果，便于观察输出；业务链路里应保持非阻塞。
     */
    public static void run() {
        DemoLog.section("2.1 map + filter：同步、一对一转换");
        Flux.just(1, 2, 3, 4)
            .filter(n -> n % 2 == 0)
            .map(n -> n * 10)
            .subscribe(v -> DemoLog.signal("filter+map", v));

        DemoLog.section("2.2 flatMap：并发订阅内部流，完成顺序不保证（v3 延迟最短）");
        List<String> flatMapResult = Flux.fromIterable(SAMPLE)
            .flatMap(OperatorsLesson::delayedEcho)
            .doOnNext(v -> DemoLog.signal("flatMap", v))
            .collectList()
            .block();
        DemoLog.line("flatMap 结果: " + flatMapResult);

        DemoLog.section("2.3 concatMap：前一个内部流完成后才订阅下一个，保持顺序");
        List<String> concatMapResult = Flux.fromIterable(SAMPLE)
            .concatMap(OperatorsLesson::delayedEcho)
            .doOnNext(v -> DemoLog.signal("concatMap", v))
            .collectList()
            .block();
        DemoLog.line("concatMap 结果: " + concatMapResult);

        DemoLog.section("2.4 switchMap：外层来新元素时取消上一个还没完成的内部流");
        List<String> switchMapResult = Flux.fromIterable(SAMPLE)
            .switchMap(OperatorsLesson::delayedEcho)
            .doOnNext(v -> DemoLog.signal("switchMap", v))
            .collectList()
            .block();
        DemoLog.line("switchMap 结果: " + switchMapResult);

        DemoLog.section("2.5 zip / concat / merge：组合多个流");
        Flux.zip(Flux.just("A", "B", "C"), Flux.just(1, 2))
            .map(tuple -> tuple.getT1() + tuple.getT2())
            .subscribe(v -> DemoLog.signal("zip(最短为准)", v));

        Flux.concat(Flux.just(1, 2), Flux.just(3, 4))
            .subscribe(v -> DemoLog.signal("concat(按顺序)", v));

        List<String> mergeResult = Flux.merge(
                Flux.just("快1", "快2").delayElements(Duration.ofMillis(60)),
                Flux.just("慢1", "慢2").delayElements(Duration.ofMillis(100)))
            .doOnNext(v -> DemoLog.signal("merge(按到达时间)", v))
            .collectList()
            .block();
        DemoLog.line("merge 结果: " + mergeResult);

        DemoLog.section("2.6 聚合与筛选：buffer / scan / reduce / distinct / take");
        Flux.range(1, 5)
            .buffer(2)
            .subscribe(v -> DemoLog.signal("buffer(2)", v));

        Flux.range(1, 5)
            .scan(Integer::sum)
            .subscribe(v -> DemoLog.signal("scan(累计并逐个输出)", v));

        Flux.range(1, 5)
            .reduce(Integer::sum)
            .subscribe(v -> DemoLog.signal("reduce(只输出最终结果)", v));

        Flux.just(1, 1, 2, 3, 3, 4)
            .distinct()
            .take(3)
            .subscribe(v -> DemoLog.signal("distinct+take(3)", v));
    }

    private static Mono<String> delayedEcho(int value) {
        long delayMillis = (4L - value) * 50L;
        return Mono.just("v" + value).delayElement(Duration.ofMillis(delayMillis));
    }
}
