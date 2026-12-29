package com.example.reactor.errors;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import reactor.util.retry.Retry;

@DisplayName("第 4 课：错误处理")
class ErrorHandlingLessonTest {

    @Nested
    @DisplayName("错误降级与转换")
    class FallbackAndMapping {

        @Test
        void onErrorReturn_usesFallbackValueAndCompletes() {
            StepVerifier.create(Mono.<Long>error(new IllegalStateException("boom"))
                    .onErrorReturn(-1L))
                .expectNext(-1L)
                .verifyComplete();
        }

        @Test
        void onErrorResume_matchingError_switchesToFallbackPublisher() {
            StepVerifier.create(Mono.<String>error(new IllegalStateException("down"))
                    .onErrorResume(IllegalStateException.class, error -> Mono.just("cached")))
                .expectNext("cached")
                .verifyComplete();
        }

        @Test
        void onErrorResume_nonMatchingError_propagatesOriginalError() {
            StepVerifier.create(Mono.<String>error(new IllegalArgumentException("bad request"))
                    .onErrorResume(IllegalStateException.class, error -> Mono.just("cached")))
                .expectError(IllegalArgumentException.class)
                .verify();
        }

        @Test
        void onErrorMap_translatesExceptionAndKeepsCause() {
            IllegalStateException original = new IllegalStateException("connection reset");
            Mono<Object> mapped = Mono.error(original)
                .onErrorMap(error -> new IllegalStateException("quote service unavailable", error));

            StepVerifier.create(mapped)
                .expectErrorSatisfies(error -> assertThat(error)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("quote service unavailable")
                    .hasCause(original))
                .verify();
        }
    }

    @Nested
    @DisplayName("重试与超时")
    class RetryAndTimeout {

        @Test
        void retryWhen_retriesUntilSourceSucceeds() {
            AtomicInteger attempts = new AtomicInteger();
            Flux<String> flaky = Flux.defer(() -> {
                int attempt = attempts.incrementAndGet();
                return attempt < 3
                    ? Flux.<String>error(new IllegalStateException("temporary"))
                    : Flux.just("ok");
            });

            StepVerifier.create(flaky.retryWhen(Retry.max(2)))
                .expectNext("ok")
                .verifyComplete();
            assertThat(attempts).hasValue(3);
        }

        @Test
        void retryWhen_exhaustedRetries_propagatesLastError() {
            AtomicInteger attempts = new AtomicInteger();
            Flux<String> alwaysFailing = Flux.defer(() -> {
                attempts.incrementAndGet();
                return Flux.<String>error(new IllegalStateException("still failing"));
            });

            StepVerifier.create(alwaysFailing.retryWhen(Retry.max(2)))
                .expectErrorSatisfies(error -> {
                    assertThat(error)
                        .hasMessageContaining("Retries exhausted");
                    assertThat(error.getCause())
                        .isInstanceOf(IllegalStateException.class)
                        .hasMessage("still failing");
                })
                .verify();
            assertThat(attempts).hasValue(3);
        }

        @Test
        void timeout_usesFallbackPublisherAfterDeadline() {
            StepVerifier.withVirtualTime(() -> Mono.<String>never()
                    .timeout(Duration.ofMillis(100), Mono.just("fallback")))
                .thenAwait(Duration.ofMillis(101))
                .expectNext("fallback")
                .verifyComplete();
        }

        @Test
        void timeout_withoutFallbackSignalsTimeoutException() {
            StepVerifier.withVirtualTime(() -> Mono.<String>never()
                    .timeout(Duration.ofMillis(100)))
                .thenAwait(Duration.ofMillis(101))
                .expectError(TimeoutException.class)
                .verify();
        }
    }
}
