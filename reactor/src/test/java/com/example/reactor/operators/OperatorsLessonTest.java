package com.example.reactor.operators;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@DisplayName("第 2 课：算子与组合")
class OperatorsLessonTest {

    @Nested
    @DisplayName("转换与异步映射")
    class Mapping {

        @Test
        void mapAndFilter_transformMatchingItemsInOrder() {
            StepVerifier.create(Flux.just(1, 2, 3, 4)
                    .filter(n -> n % 2 == 0)
                    .map(n -> n * 10))
                .expectNext(20, 40)
                .verifyComplete();
        }

        @Test
        void flatMap_doesNotPreserveOrderWhenInnerDelaysDiffer() {
            StepVerifier.withVirtualTime(() -> Flux.just(1, 2, 3)
                    .flatMap(OperatorsLessonTest::delayedEcho))
                .thenAwait(Duration.ofMillis(200))
                .expectNext("v3", "v2", "v1")
                .verifyComplete();
        }

        @Test
        void concatMap_preservesOrderByWaitingForEachInner() {
            StepVerifier.withVirtualTime(() -> Flux.just(1, 2, 3)
                    .concatMap(OperatorsLessonTest::delayedEcho))
                .thenAwait(Duration.ofMillis(300))
                .expectNext("v1", "v2", "v3")
                .verifyComplete();
        }

        @Test
        void switchMap_cancelsPreviousInnerWhenNewOuterItemArrives() {
            StepVerifier.withVirtualTime(() -> Flux.just(1, 2, 3)
                    .switchMap(OperatorsLessonTest::delayedEcho))
                .thenAwait(Duration.ofMillis(200))
                .expectNext("v3")
                .verifyComplete();
        }
    }

    @Nested
    @DisplayName("组合多个流")
    class Combining {

        @Test
        void zip_pairsByIndexAndStopsAtShortestSource() {
            StepVerifier.create(Flux.zip(Flux.just("A", "B", "C"), Flux.just(1, 2))
                    .map(tuple -> tuple.getT1() + tuple.getT2()))
                .expectNext("A1", "B2")
                .verifyComplete();
        }

        @Test
        void concat_keepsSourceOrder() {
            StepVerifier.create(Flux.concat(Flux.just(1, 2), Flux.just(3, 4)))
                .expectNext(1, 2, 3, 4)
                .verifyComplete();
        }

        @Test
        void merge_interleavesByArrivalTime() {
            StepVerifier.withVirtualTime(() -> Flux.merge(
                    Flux.just("快1", "快2").delayElements(Duration.ofMillis(30)),
                    Flux.just("慢1", "慢2").delayElements(Duration.ofMillis(100))))
                .thenAwait(Duration.ofMillis(250))
                .expectNext("快1", "快2", "慢1", "慢2")
                .verifyComplete();
        }
    }

    @Nested
    @DisplayName("聚合与筛选")
    class Aggregating {

        @Test
        void buffer_groupsElementsIntoBatches() {
            StepVerifier.create(Flux.range(1, 5).buffer(2))
                .expectNext(List.of(1, 2), List.of(3, 4), List.of(5))
                .verifyComplete();
        }

        @Test
        void scan_emitsRunningTotalsIncludingFirstItem() {
            StepVerifier.create(Flux.range(1, 5).scan(Integer::sum))
                .expectNext(1, 3, 6, 10, 15)
                .verifyComplete();
        }

        @Test
        void reduce_emitsOnlyFinalTotal() {
            StepVerifier.create(Flux.range(1, 5).reduce(Integer::sum))
                .expectNext(15)
                .verifyComplete();
        }

        @Test
        void distinctAndTake_deduplicateAndStopEarly() {
            StepVerifier.create(Flux.just(1, 1, 2, 3, 3, 4).distinct().take(3))
                .expectNext(1, 2, 3)
                .verifyComplete();
        }
    }

    private static Mono<String> delayedEcho(int value) {
        long delayMillis = (4L - value) * 50L;
        return Mono.just("v" + value).delayElement(Duration.ofMillis(delayMillis));
    }
}
