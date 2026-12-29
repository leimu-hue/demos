package com.example.reactor.hot;

import com.example.reactor.support.DemoLog;
import reactor.core.publisher.ConnectableFlux;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

/**
 * 第 6 课：热发布者、Sink、ConnectableFlux 与多播。
 *
 * <p>冷流为每个订阅者重新生产数据；热流共享同一次生产过程，后来的订阅者可能错过历史。
 * publish / replay / share 决定何时连接上游、是否缓存历史以及如何共享。
 */
public final class HotPublisherLesson {

    private HotPublisherLesson() {
    }

    /**
     * 运行第 6 课演示。
     */
    public static void run() {
        DemoLog.section("6.1 Sink：手动推送的热流，后来的订阅者收不到历史");
        Sinks.Many<String> news = Sinks.many().multicast().onBackpressureBuffer();
        news.asFlux().subscribe(v -> DemoLog.signal("订阅者A", v));
        emit(news, "新闻1");
        emit(news, "新闻2");
        news.asFlux().subscribe(v -> DemoLog.signal("订阅者B", v));
        emit(news, "新闻3");
        DemoLog.line("[complete] " + news.tryEmitComplete());

        DemoLog.section("6.2 publish().connect()：等订阅者就位后手动连接上游");
        ConnectableFlux<Integer> connectable = Flux.range(1, 3)
            .doOnSubscribe(subscription -> DemoLog.line("[源] 被订阅"))
            .publish();
        connectable.subscribe(v -> DemoLog.signal("订阅者A", v));
        connectable.subscribe(v -> DemoLog.signal("订阅者B", v));
        DemoLog.line("connect() 之前：两个订阅者都在等，尚未产生任何元素");
        connectable.connect();

        DemoLog.section("6.3 replay(2)：新订阅者补发最近 2 个元素");
        ConnectableFlux<Integer> replay = Flux.range(1, 4)
            .doOnSubscribe(subscription -> DemoLog.line("[replay 源] 被订阅"))
            .replay(2);
        replay.connect();
        DemoLog.line("源已执行完并缓存最近 2 个元素，稍后再订阅仍能收到 3、4");
        replay.subscribe(v -> DemoLog.signal("稍后订阅者", v));

        DemoLog.section("6.4 share()：共享订阅，但不缓存历史");
        Flux<Integer> shared = Flux.range(1, 3)
            .doOnSubscribe(subscription -> DemoLog.line("[share 源] 被订阅"))
            .share();
        DemoLog.line("订阅者A 同步收完 1、2、3 后连接结束；订阅者B 再订阅会重新触发上游");
        shared.subscribe(v -> DemoLog.signal("share 订阅者A", v));
        shared.subscribe(v -> DemoLog.signal("share 订阅者B", v));
    }

    private static void emit(Sinks.Many<String> sink, String value) {
        DemoLog.line("[emit] " + value + " -> " + sink.tryEmitNext(value));
    }
}
