package com.example.reactor.capstone;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@DisplayName("第 8 课：报价流水线")
class QuotePipelineTest {

    private static final Duration TIMEOUT = Duration.ofMillis(100);

    @Nested
    @DisplayName("quoteOne 单个订单询价")
    class QuoteOne {

        @Test
        void quoteOne_priceLookupSucceeds_returnsPricedQuote() {
            QuotePipeline pipeline = pipeline(orderId -> Mono.just(199L));

            StepVerifier.create(pipeline.quoteOne("A-100"))
                .expectNext(Quote.priced("A-100", 199L))
                .verifyComplete();
        }

        @Test
        void quoteOne_firstAttemptFails_retriesOnceAndSucceeds() {
            AtomicInteger attempts = new AtomicInteger();
            QuotePipeline pipeline = pipeline(orderId -> {
                int attempt = attempts.incrementAndGet();
                return attempt == 1
                    ? Mono.<Long>error(new IllegalStateException("temporary"))
                    : Mono.just(299L);
            });

            StepVerifier.create(pipeline.quoteOne("B-200"))
                .expectNext(Quote.priced("B-200", 299L))
                .verifyComplete();
            assertThat(attempts).hasValue(2);
        }

        @Test
        void quoteOne_alwaysFails_fallsBackAfterSingleRetry() {
            AtomicInteger attempts = new AtomicInteger();
            QuotePipeline pipeline = pipeline(orderId -> {
                attempts.incrementAndGet();
                return Mono.<Long>error(new IllegalStateException("down"));
            });

            StepVerifier.create(pipeline.quoteOne("C-300"))
                .expectNext(Quote.fallback("C-300"))
                .verifyComplete();
            assertThat(attempts).hasValue(2);
        }

        @Test
        void quoteOne_slowLookup_timesOutOnEachAttemptThenFallsBack() {
            QuotePipeline pipeline = pipeline(orderId ->
                Mono.delay(Duration.ofSeconds(5)).thenReturn(999L));

            StepVerifier.withVirtualTime(() -> pipeline.quoteOne("slow-1"))
                .thenAwait(Duration.ofMillis(201))
                .expectNext(Quote.fallback("slow-1"))
                .verifyComplete();
        }

        @ParameterizedTest(name = "orderId=[{0}]")
        @NullAndEmptySource
        @ValueSource(strings = {"   "})
        void quoteOne_invalidOrderId_throwsBeforeCallingLookup(String orderId) {
            AtomicInteger lookups = new AtomicInteger();
            QuotePipeline pipeline = pipeline(id -> {
                lookups.incrementAndGet();
                return Mono.just(1L);
            });

            assertThatThrownBy(() -> pipeline.quoteOne(orderId))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("orderId");
            assertThat(lookups).hasValue(0);
        }
    }

    @Nested
    @DisplayName("quoteAll 批量询价")
    class QuoteAll {

        @Test
        void quoteAll_mixedResults_returnsEveryOrderWithFallbackForFailures() {
            Map<String, Mono<Long>> responses = Map.of(
                "ok", Mono.just(100L),
                "fail", Mono.<Long>error(new IllegalStateException("down")));
            QuotePipeline pipeline = pipeline(responses::get);

            StepVerifier.create(pipeline.quoteAll(List.of("ok", "fail", "ok"), 2))
                .expectNext(
                    Quote.priced("ok", 100L),
                    Quote.fallback("fail"),
                    Quote.priced("ok", 100L))
                .verifyComplete();
        }

        @Test
        void quoteAll_emptyOrderList_completesWithoutCallingLookup() {
            AtomicInteger lookups = new AtomicInteger();
            QuotePipeline pipeline = pipeline(orderId -> {
                lookups.incrementAndGet();
                return Mono.just(1L);
            });

            StepVerifier.create(pipeline.quoteAll(List.of(), 2))
                .verifyComplete();
            assertThat(lookups).hasValue(0);
        }

        @Test
        void quoteAll_nonPositiveConcurrency_throwsIllegalArgumentException() {
            QuotePipeline pipeline = pipeline(orderId -> Mono.just(1L));

            assertThatThrownBy(() -> pipeline.quoteAll(List.of("A-100"), 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("concurrency");
        }

        @Test
        void quoteAll_invalidOrderIdInList_throwsBeforeCallingAnyLookup() {
            AtomicInteger lookups = new AtomicInteger();
            QuotePipeline pipeline = pipeline(orderId -> {
                lookups.incrementAndGet();
                return Mono.just(1L);
            });

            assertThatThrownBy(() -> pipeline.quoteAll(List.of("A-100", " "), 2))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("orderId");
            assertThat(lookups).hasValue(0);
        }
    }

    private static QuotePipeline pipeline(Function<String, Mono<Long>> priceLookup) {
        return new QuotePipeline(priceLookup, TIMEOUT);
    }
}
