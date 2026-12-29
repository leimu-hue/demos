package com.example.reactor.basics;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@DisplayName("第 1 课：Flux / Mono 与冷流")
class BasicsLessonTest {

    @Nested
    @DisplayName("Flux 与 Mono")
    class FluxAndMono {

        @Test
        void fluxJust_emitsItemsInOrder_thenCompletes() {
            StepVerifier.create(Flux.just("read", "learn", "practice"))
                .expectNext("read", "learn", "practice")
                .verifyComplete();
        }

        @Test
        void monoJust_emitsSingleValue_thenCompletes() {
            StepVerifier.create(Mono.just("one-result"))
                .expectNext("one-result")
                .verifyComplete();
        }

        @Test
        void monoEmpty_completesWithoutValues() {
            StepVerifier.create(Mono.<String>empty())
                .verifyComplete();
        }
    }

    @Nested
    @DisplayName("惰性与冷发布者")
    class LazinessAndColdness {

        @Test
        void justWithoutSubscriber_doesNotRunSideEffect() {
            AtomicInteger seen = new AtomicInteger();
            Flux<Integer> pipeline = Flux.just(1, 2).doOnNext(value -> seen.incrementAndGet());

            assertThat(seen).hasValue(0);

            StepVerifier.create(pipeline)
                .expectNext(1, 2)
                .verifyComplete();
            assertThat(seen).hasValue(2);
        }

        @Test
        void defer_isEvaluatedLazilyAndOncePerSubscriber() {
            AtomicInteger created = new AtomicInteger();
            Flux<Integer> deferred = Flux.defer(() -> {
                created.incrementAndGet();
                return Flux.range(1, 2);
            });

            assertThat(created).hasValue(0);

            StepVerifier.create(deferred)
                .expectNext(1, 2)
                .verifyComplete();
            assertThat(created).hasValue(1);

            StepVerifier.create(deferred)
                .expectNext(1, 2)
                .verifyComplete();
            assertThat(created).hasValue(2);
        }

        @Test
        void coldRange_givesEachSubscriberAFullIndependentSequence() {
            Flux<Integer> cold = Flux.range(1, 3);
            List<Integer> first = new ArrayList<>();
            List<Integer> second = new ArrayList<>();

            cold.subscribe(first::add);
            cold.subscribe(second::add);

            assertThat(first).containsExactly(1, 2, 3);
            assertThat(second).containsExactly(1, 2, 3);
        }
    }

    @Nested
    @DisplayName("常见创建方式")
    class Creation {

        @Test
        void fromIterable_emitsAllElementsInOrder() {
            StepVerifier.create(Flux.fromIterable(List.of("a", "b", "c")))
                .expectNext("a", "b", "c")
                .verifyComplete();
        }

        @Test
        void generate_usesStateToProduceFiniteSequence() {
            Flux<String> ticks = Flux.<String, Integer>generate(() -> 0, (state, sink) -> {
                int next = state + 1;
                sink.next("tick-" + next);
                if (next == 3) {
                    sink.complete();
                }
                return next;
            });

            StepVerifier.create(ticks)
                .expectNext("tick-1", "tick-2", "tick-3")
                .verifyComplete();
        }

        @Test
        void fromCallable_doesNotInvokeCallableBeforeSubscription() {
            AtomicInteger calls = new AtomicInteger();
            Mono<String> callable = Mono.fromCallable(() -> {
                calls.incrementAndGet();
                return "value";
            });

            assertThat(calls).hasValue(0);

            StepVerifier.create(callable)
                .expectNext("value")
                .verifyComplete();
            assertThat(calls).hasValue(1);
        }
    }
}
