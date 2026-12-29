package com.example.reactor.hot;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.ConnectableFlux;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;
import reactor.core.publisher.Sinks.EmitResult;
import reactor.test.StepVerifier;

@DisplayName("第 6 课：热流与多播")
class HotPublisherLessonTest {

    @Test
    void hotSink_lateSubscriberOnlyReceivesItemsEmittedAfterSubscribing() {
        Sinks.Many<String> news = Sinks.many().multicast().onBackpressureBuffer();
        List<String> first = new ArrayList<>();
        List<String> second = new ArrayList<>();

        news.asFlux().subscribe(first::add);
        assertThat(news.tryEmitNext("A")).isEqualTo(EmitResult.OK);
        assertThat(news.tryEmitNext("B")).isEqualTo(EmitResult.OK);

        news.asFlux().subscribe(second::add);
        assertThat(news.tryEmitNext("C")).isEqualTo(EmitResult.OK);
        assertThat(news.tryEmitComplete()).isEqualTo(EmitResult.OK);

        assertThat(first).containsExactly("A", "B", "C");
        assertThat(second).containsExactly("C");
    }

    @Test
    void publishAndConnect_doesNotEmitUntilConnected_thenMulticastsToAllSubscribers() {
        ConnectableFlux<Integer> connectable = Flux.range(1, 3).publish();
        List<Integer> first = new ArrayList<>();
        List<Integer> second = new ArrayList<>();

        connectable.subscribe(first::add);
        connectable.subscribe(second::add);
        assertThat(first).isEmpty();
        assertThat(second).isEmpty();

        connectable.connect();

        assertThat(first).containsExactly(1, 2, 3);
        assertThat(second).containsExactly(1, 2, 3);
    }

    @Test
    void autoConnect_subscribesToSourceOnlyAfterThresholdIsReached() {
        AtomicInteger sourceSubscriptions = new AtomicInteger();
        Flux<Integer> connectable = Flux.range(1, 2)
            .doOnSubscribe(subscription -> sourceSubscriptions.incrementAndGet())
            .publish()
            .autoConnect(2);
        List<Integer> first = new ArrayList<>();
        List<Integer> second = new ArrayList<>();

        connectable.subscribe(first::add);
        assertThat(sourceSubscriptions).hasValue(0);
        assertThat(first).isEmpty();

        connectable.subscribe(second::add);

        assertThat(sourceSubscriptions).hasValue(1);
        assertThat(first).containsExactly(1, 2);
        assertThat(second).containsExactly(1, 2);
    }

    @Test
    void replay_cachesLastNItemsForLateSubscribers() {
        ConnectableFlux<Integer> replay = Flux.range(1, 4).replay(2);

        replay.connect();

        StepVerifier.create(replay)
            .expectNext(3, 4)
            .verifyComplete();
        StepVerifier.create(replay)
            .expectNext(3, 4)
            .verifyComplete();
    }

    @Test
    void share_resubscribesToColdSourceAfterPreviousSubscriptionCompleted() {
        AtomicInteger sourceSubscriptions = new AtomicInteger();
        Flux<Integer> shared = Flux.range(1, 2)
            .doOnSubscribe(subscription -> sourceSubscriptions.incrementAndGet())
            .share();

        StepVerifier.create(shared)
            .expectNext(1, 2)
            .verifyComplete();
        assertThat(sourceSubscriptions).hasValue(1);

        StepVerifier.create(shared)
            .expectNext(1, 2)
            .verifyComplete();
        assertThat(sourceSubscriptions).hasValue(2);
    }
}
