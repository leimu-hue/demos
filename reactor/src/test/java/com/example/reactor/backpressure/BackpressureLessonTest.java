package com.example.reactor.backpressure;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.core.Exceptions;
import reactor.core.publisher.BufferOverflowStrategy;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;
import reactor.test.publisher.TestPublisher;

@DisplayName("第 5 课：背压")
class BackpressureLessonTest {

    @Test
    void stepVerifier_deliversItemsOnlyWhenRequested() {
        StepVerifier.create(Flux.range(1, 5), 0)
            .thenRequest(2)
            .expectNext(1, 2)
            .thenRequest(3)
            .expectNext(3, 4, 5)
            .verifyComplete();
    }

    @Test
    void onBackpressureBuffer_boundedBuffer_deliversBufferedItemsThenSignalsOverflow() {
        TestPublisher<Integer> source = pushySource();

        StepVerifier.create(source.flux().onBackpressureBuffer(2), 0)
            .then(() -> source.next(1, 2, 3))
            .thenRequest(2)
            .expectNext(1, 2)
            .expectErrorMatches(Exceptions::isOverflow)
            .verify();
    }

    @Test
    void onBackpressureDrop_discardsItemsWhileThereIsNoDemand() {
        TestPublisher<Integer> source = pushySource();

        StepVerifier.create(source.flux().onBackpressureDrop(), 0)
            .then(() -> source.next(1, 2, 3))
            .thenRequest(3)
            .then(source::complete)
            .verifyComplete();
    }

    @Test
    void onBackpressureLatest_keepsOnlyLatestItemWhileThereIsNoDemand() {
        TestPublisher<Integer> source = pushySource();

        StepVerifier.create(source.flux().onBackpressureLatest(), 0)
            .then(() -> source.next(1, 2, 3))
            .thenRequest(1)
            .expectNext(3)
            .then(source::complete)
            .verifyComplete();
    }

    @Test
    void onBackpressureBuffer_dropOldestStrategy_keepsNewestItemsAndReportsDropped() {
        TestPublisher<Integer> source = pushySource();
        AtomicInteger dropped = new AtomicInteger();

        StepVerifier.create(source.flux().onBackpressureBuffer(
                2, value -> dropped.incrementAndGet(), BufferOverflowStrategy.DROP_OLDEST), 0)
            .then(() -> source.next(1, 2, 3, 4))
            .thenRequest(2)
            .expectNext(3, 4)
            .then(source::complete)
            .verifyComplete();

        assertThat(dropped).hasValue(2);
    }

    private static TestPublisher<Integer> pushySource() {
        return TestPublisher.createNoncompliant(TestPublisher.Violation.REQUEST_OVERFLOW);
    }
}
