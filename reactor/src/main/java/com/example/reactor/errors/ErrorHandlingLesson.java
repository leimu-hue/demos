package com.example.reactor.errors;

import com.example.reactor.support.DemoLog;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

/**
 * 第 4 课：错误处理。
 *
 * <p>错误在 Reactor 中是一个终止信号；可以用 onErrorReturn / onErrorResume 降级，用 onErrorMap 转换语义，
 * 用 retryWhen 重试，用 timeout 限制等待时间。没有兜底的错误最终必须由订阅者处理。
 */
public final class ErrorHandlingLesson {

    private ErrorHandlingLesson() {
    }

    /**
     * 运行第 4 课演示。
     */
    public static void run() {
        DemoLog.section("4.1 onErrorReturn：用默认值兜底");
        failingMono("价格服务不可用")
            .onErrorReturn(-1L)
            .subscribe(v -> DemoLog.signal("onErrorReturn", v));

        DemoLog.section("4.2 onErrorResume：切换到备用流（可以记录日志或调用缓存）");
        failingMono("主服务失败")
            .onErrorResume(ex -> {
                DemoLog.line("捕获异常: " + ex.getMessage());
                return Mono.just(99L);
            })
            .subscribe(v -> DemoLog.signal("onErrorResume", v));

        DemoLog.section("4.3 onErrorMap：把底层异常翻译成对调用方有意义的异常");
        failingMono("底层连接被重置")
            .onErrorMap(ex -> new IllegalStateException("报价服务暂不可用", ex))
            .subscribe(
                v -> DemoLog.signal("next", v),
                ex -> DemoLog.signal("onError", ex.getClass().getSimpleName() + ": " + ex.getMessage()));

        DemoLog.section("4.4 retryWhen(Retry.max(2))：最多重试 2 次；耗尽时抛出 RetryExhaustedException");
        AtomicInteger attempts = new AtomicInteger();
        Flux.defer(() -> {
            int attempt = attempts.incrementAndGet();
            DemoLog.line("第 " + attempt + " 次尝试");
            return attempt < 3
                ? Flux.error(new IllegalStateException("临时失败"))
                : Flux.just("第 " + attempt + " 次成功");
        })
            .retryWhen(Retry.max(2))
            .subscribe(v -> DemoLog.signal("retry", v));

        DemoLog.section("4.5 timeout：等待 100ms 未返回就降级");
        // 演示在 main 边界等待，避免程序先退出而看不到异步降级结果。
        Mono.delay(Duration.ofMillis(500))
            .map(ignored -> "慢响应")
            .timeout(Duration.ofMillis(100), Mono.just("降级结果"))
            .doOnNext(v -> DemoLog.signal("timeout", v))
            .block();

        DemoLog.section("4.6 没有兜底时，错误终止序列并交给订阅者");
        failingMono("没有兜底的错误")
            .subscribe(
                v -> DemoLog.signal("next", v),
                ex -> DemoLog.signal("onError(未处理)", ex.getMessage()));
    }

    private static Mono<Long> failingMono(String message) {
        return Mono.error(new IllegalStateException(message));
    }
}
