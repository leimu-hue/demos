package com.example.reactor.backpressure;

import com.example.reactor.support.DemoLog;
import java.util.concurrent.atomic.AtomicBoolean;
import org.reactivestreams.Publisher;
import org.reactivestreams.Subscription;
import reactor.core.publisher.BaseSubscriber;
import reactor.core.publisher.Flux;

/**
 * 第 5 课：背压（Backpressure）。
 *
 * <p>Reactive Streams 用下游的 {@code request(n)} 表达需求。规范的发布者会遵守需求；
 * 对不遵守背压的推送型源，可以用 onBackpressureBuffer / Drop / Latest 等策略保护下游。
 */
public final class BackpressureLesson {

    private BackpressureLesson() {
    }

    /**
     * 运行第 5 课演示。
     */
    public static void run() {
        DemoLog.section("5.1 订阅者按需 request(2)：上游就只发 2 个，再要再发");
        Flux.range(1, 5)
            .doOnRequest(n -> DemoLog.signal("上游收到 request", n))
            .subscribe(new BaseSubscriber<>() {
                @Override
                protected void hookOnSubscribe(Subscription subscription) {
                    DemoLog.line("[订阅] 先 request(2)");
                    request(2);
                }

                @Override
                protected void hookOnNext(Integer value) {
                    DemoLog.signal("收到", value);
                    if (value % 2 == 0) {
                        DemoLog.line("[处理完一批] 再 request(2)");
                        request(2);
                    }
                }

                @Override
                protected void hookOnComplete() {
                    DemoLog.line("[完成]");
                }
            });

        DemoLog.section("5.2 推送型源 + onBackpressureBuffer(2)：积压消费完后收到溢出错误");
        BaseSubscriber<Integer> bufferSubscriber = new BaseSubscriber<>() {
            @Override
            protected void hookOnSubscribe(Subscription subscription) {
                request(1);
            }

            @Override
            protected void hookOnNext(Integer value) {
                DemoLog.signal("buffer(2) 收到", value);
            }

            @Override
            protected void hookOnError(Throwable throwable) {
                DemoLog.signal("buffer(2) onError",
                    throwable.getClass().getSimpleName() + ": " + throwable.getMessage());
            }
        };
        nonCompliantRange(1, 5)
            .onBackpressureBuffer(2)
            .subscribe(bufferSubscriber);
        DemoLog.line("[源已同步推完] 收到 1，缓冲了 2、3，4 触发溢出；再 request(3) 消费积压后才会收到错误");
        bufferSubscriber.request(3);

        DemoLog.section("5.3 onBackpressureLatest()：没有需求时只保留最新元素，中间元素被覆盖");
        BaseSubscriber<Integer> latestSubscriber = new BaseSubscriber<>() {
            @Override
            protected void hookOnSubscribe(Subscription subscription) {
                request(1);
            }

            @Override
            protected void hookOnNext(Integer value) {
                DemoLog.signal("latest 收到", value);
            }

            @Override
            protected void hookOnComplete() {
                DemoLog.line("[latest 完成]");
            }

            @Override
            protected void hookOnError(Throwable throwable) {
                DemoLog.signal("latest onError", throwable.getMessage());
            }
        };
        nonCompliantRange(1, 5)
            .onBackpressureLatest()
            .subscribe(latestSubscriber);
        DemoLog.line("[源已同步推完 5 个元素] 再 request(1)，只会拿到最新的 5");
        latestSubscriber.request(1);
    }

    /**
     * 故意违反 Reactive Streams 规则的发布者：无视下游需求，一次推完所有元素。
     *
     * <p>仅用于演示 onBackpressure* 算子的保护效果；真实代码不要这样实现 Publisher。
     */
    private static Flux<Integer> nonCompliantRange(int startInclusive, int endInclusive) {
        Publisher<Integer> publisher = subscriber -> {
            AtomicBoolean cancelled = new AtomicBoolean();
            subscriber.onSubscribe(new Subscription() {
                @Override
                public void request(long n) {
                    // 故意忽略下游需求，仅用于模拟不守规矩的推送源。
                }

                @Override
                public void cancel() {
                    cancelled.set(true);
                }
            });
            for (int value = startInclusive; value <= endInclusive && !cancelled.get(); value++) {
                subscriber.onNext(value);
            }
            if (!cancelled.get()) {
                subscriber.onComplete();
            }
        };
        return Flux.from(publisher);
    }
}
