package com.example.reactor.schedulers;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Scheduler;
import reactor.core.scheduler.Schedulers;
import reactor.test.StepVerifier;

@DisplayName("第 3 课：调度器与线程切换")
class SchedulersLessonTest {

    @Test
    void publishOn_switchesDownstreamOperatorsToAnotherThread() {
        Scheduler publisher = Schedulers.newSingle("publish");
        try {
            String callerThread = Thread.currentThread().getName();

            StepVerifier.create(Flux.just("A")
                    .map(value -> Thread.currentThread().getName())
                    .publishOn(publisher)
                    .map(upstreamThread -> upstreamThread + " -> " + Thread.currentThread().getName()))
                .expectNextMatches(chain -> chain.startsWith(callerThread + " -> publish-"))
                .verifyComplete();
        } finally {
            publisher.dispose();
        }
    }

    @Test
    void subscribeOn_movesUpstreamSubscriptionAndExecutionToAnotherThread() {
        Scheduler subscriber = Schedulers.newSingle("sub");
        Scheduler publisher = Schedulers.newSingle("pub");
        try {
            StepVerifier.create(Flux.just("A")
                    .map(value -> Thread.currentThread().getName())
                    .subscribeOn(subscriber)
                    .map(upstreamThread -> upstreamThread + " -> " + Thread.currentThread().getName())
                    .publishOn(publisher)
                    .map(chain -> chain + " -> " + Thread.currentThread().getName()))
                .expectNextMatches(SchedulersLessonTest::isExpectedThreeStageChain)
                .verifyComplete();
        } finally {
            subscriber.dispose();
            publisher.dispose();
        }
    }

    @Test
    void boundedElastic_runsBlockingCallableOnItsOwnThread() {
        StepVerifier.create(Mono.fromCallable(() -> Thread.currentThread().getName())
                .subscribeOn(Schedulers.boundedElastic()))
            .expectNextMatches(threadName -> threadName.startsWith("boundedElastic-"))
            .verifyComplete();
    }

    private static boolean isExpectedThreeStageChain(String chain) {
        String[] stages = chain.split(" -> ");
        return stages.length == 3
            && stages[0].startsWith("sub-")
            && stages[1].equals(stages[0])
            && stages[2].startsWith("pub-")
            && !stages[2].equals(stages[0]);
    }
}
