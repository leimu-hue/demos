package com.example.reactor.context;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import reactor.util.context.Context;

@DisplayName("第 7 课：Context")
class ContextLessonTest {

    @Test
    void contextWrite_isVisibleToUpstreamDeferContextual() {
        StepVerifier.create(Mono.deferContextual(context -> Mono.just(context.get("user")))
                .contextWrite(Context.of("user", "alice")))
            .expectNext("alice")
            .verifyComplete();
    }

    @Test
    void contextWrite_isVisibleInsideFlatMapInnerPublisher() {
        StepVerifier.create(Flux.range(1, 2)
                .flatMap(orderId -> Mono.deferContextual(context ->
                    Mono.just(orderId + ":" + context.get("user"))))
                .contextWrite(Context.of("user", "alice")))
            .expectNext("1:alice", "2:alice")
            .verifyComplete();
    }

    @Test
    void contextWrite_isNotVisibleToDownstreamOperators() {
        StepVerifier.create(Mono.deferContextual(context ->
                    Mono.just("up:" + context.getOrDefault("user", "none")))
                .contextWrite(Context.of("user", "alice"))
                .flatMap(upstream -> Mono.deferContextual(context ->
                    Mono.just(upstream + ",down:" + context.getOrDefault("user", "none")))))
            .expectNext("up:alice,down:none")
            .verifyComplete();
    }

    @Test
    void chainedContextWrites_areMergedFromDownstreamToUpstream() {
        StepVerifier.create(Mono.deferContextual(context ->
                    Mono.just(context.get("user") + "/" + context.get("traceId")))
                .contextWrite(context -> context.put("traceId", "trace-1"))
                .contextWrite(Context.of("user", "alice")))
            .expectNext("alice/trace-1")
            .verifyComplete();
    }

    @Test
    void contextWrite_doesNotLeakToAnotherSubscription() {
        Mono<String> readsUser = Mono.deferContextual(context ->
            Mono.just(context.getOrDefault("user", "anonymous").toString()));

        StepVerifier.create(readsUser.contextWrite(Context.of("user", "alice")))
            .expectNext("alice")
            .verifyComplete();
        StepVerifier.create(readsUser)
            .expectNext("anonymous")
            .verifyComplete();
    }
}
