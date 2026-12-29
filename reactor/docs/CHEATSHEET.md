# Project Reactor 速查表

配合本项目使用。示例默认已静态导入 `Flux`、`Mono` 等类型，并假设你已了解第 1 课的内容。

## 1. 创建发布者

| 需求 | 写法 | 备注 |
|---|---|---|
| 已知若干元素 | `Flux.just("a", "b")` / `Mono.just("a")` | 元素不能是 `null` |
| 从集合创建 | `Flux.fromIterable(list)` | 订阅时才遍历集合 |
| 整数范围 | `Flux.range(1, 5)` | 1..5，共 5 个 |
| 空序列 | `Flux.empty()` / `Mono.empty()` | 只发 `onComplete` |
| 直接报错 | `Flux.error(ex)` / `Mono.error(ex)` | 只发 `onError` |
| 订阅时才计算 | `Mono.defer(() -> ...)` / `Flux.defer(() -> ...)` | 每个订阅者独立执行，常用于每次重新调用远程服务 |
| 包装可能抛异常的调用 | `Mono.fromCallable(() -> call())` | 惰性；异常转为 `onError` |
| 有状态地逐个生成 | `Flux.generate(() -> 0, (state, sink) -> ...)` | 同步生成，适合简单状态机 |
| 定时发出 | `Flux.interval(Duration.ofSeconds(1))` | 默认在 `Schedulers.parallel()` 上运行，记得 `take(n)` 或取消 |
| 桥接回调/推送 API | `Flux.create(sink -> ...)` | 用 `sink.next/complete/error`；注意多线程与背压，入门阶段先掌握 `Sinks` |
| 延迟产生一个值 | `Mono.delay(Duration.ofMillis(100)).map(...)` | 默认在 `parallel` 上计时；测试可用虚拟时间 |
| 资源清理 | `Flux.using(...)` / `Mono.usingWhen(...)` | 需要确定清理资源时再深入，参见官方 Cleaning Up 章节 |

`Flux.just` 和 `Flux.defer` 的区别：

```java
Flux.just(loadFromDb());                 // 组装时立刻执行 loadFromDb
Flux.defer(() -> Flux.just(loadFromDb())); // 每次订阅时执行
```

## 2. 转换与过滤

| 需求 | 写法 | 要点 |
|---|---|---|
| 同步一对一转换 | `map(v -> v * 2)` | 不要在 `map` 里返回 `Mono` / `Flux`，否则会嵌套 |
| 过滤 | `filter(v -> v > 0)` | 不满足就丢弃 |
| 异步映射，可并发 | `flatMap(v -> asyncCall(v))` | 立即订阅多个内部流，**完成顺序不保证** |
| 异步映射，保持顺序 | `concatMap(v -> asyncCall(v))` | 前一个内部流完成后再订阅下一个，慢但有序 |
| 只关心最新内部流 | `switchMap(v -> search(v))` | 新外层元素到来时取消上一个未完成的内部流，适合搜索联想 |
| 并发订阅但保序 | `flatMapSequential(v -> asyncCall(v))` | 内部流并发执行，结果按外层顺序排队输出 |
| 空流时给默认值 | `defaultIfEmpty(fallback)` | 只处理“空”，不吞错误 |
| 空流时切换备用流 | `switchIfEmpty(Flux.just("fallback"))` | 备用流也可以是异步调用 |
| 忽略元素，只等完成 | `then()` / `then(Mono.just("done"))` | `then()` 返回 `Mono<Void>` |
| 去重 | `distinct()` | 内部记录已见元素，长流注意内存 |
| 只取前 n 个 / 跳过 n 个 | `take(3)` / `skip(1)` | `take` 提前取消上游 |
| 按条件取 | `takeWhile(pred)` / `takeUntil(pred)` | `takeWhile` 遇到不满足就停；`takeUntil` 包含第一个满足条件的元素 |
| 取到另一个信号才停 | `takeUntilOther(other)` | 常见于超时/取消开关 |
| 副作用（日志、计数） | `doOnNext` / `doOnSubscribe` / `doOnRequest` / `doOnError` / `doFinally` | 不改变信号本身；`doFinally` 在完成、出错、取消后都执行 |

记忆：

```text
flatMap      = 一起跑，谁先完成谁先出（不保序）
concatMap    = 排队跑，一个一个完成（保序，慢）
switchMap    = 只留最新的（新的来了旧的取消）
```

## 3. 组合多个流

| 需求 | 写法 | 要点 |
|---|---|---|
| 按索引配对 | `Flux.zip(fluxA, fluxB)` → `Tuple2`；`Flux.zip(a, b, (x, y) -> ...)` | 以最短的源结束为准；`Mono.zip(a, b)` 并行等待两个结果 |
| 顺序拼接 | `Flux.concat(a, b)` / `a.concatWith(b)` | 先消费完 `a` 再订阅 `b`，保持顺序 |
| 按到达时间合并 | `Flux.merge(a, b)` / `a.mergeWith(b)` | 同时订阅，谁先到谁先出；总耗时接近最慢的源 |
| 取最新值组合 | `Flux.combineLatest(a, b, (x, y) -> ...)` | 任一源发出新值时，用各源最新值组合；直到所有源都有值后才开始 |

`concat` 和 `merge` 的选择看业务：需要顺序用 `concat` / `concatMap`，只需要尽快拿到全部结果用 `merge` / `flatMap`。

## 4. 聚合与批处理

| 需求 | 写法 | 返回 |
|---|---|---|
| 分批收集 | `buffer(2)` | `Flux<List<T>>`，最后一批可能不满 |
| 按时间/大小分批 | `Flux.range(1, 100).bufferTimeout(10, Duration.ofMillis(200))` | 达到数量或时间任一条件就出一批 |
| 切成子流 | `window(3)` | `Flux<Flux<T>>`，通常再 `concatMap(Flux::collectList)` |
| 收集为列表 | `collectList()` | `Mono<List<T>>` |
| 收集为 Map | `collectMap(keyMapper, valueMapper)` | `Mono<Map<K, V>>`，重复 key 取后到的值 |
| 逐个输出累计值 | `scan(Integer::sum)` | `Flux<T>`，包含第一个元素本身 |
| 只输出最终累计值 | `reduce(Integer::sum)` | `Mono<T>`，空流时为空 Mono |
| 统计数量 | `count()` | `Mono<Long>` |
| 转为 CompletableFuture | `toFuture()` | 只建议在边界桥接传统代码时使用 |

## 5. 错误处理

| 需求 | 写法 | 要点 |
|---|---|---|
| 出错用默认值 | `onErrorReturn(-1L)` | 吞掉所有错误，适合能降级的读场景 |
| 出错切换备用流 | `onErrorResume(ex -> fallbackMono)` | 可在 lambda 里记日志、查缓存 |
| 只对某类异常降级 | `onErrorResume(TimeoutException.class, ex -> fallback)` | 其他异常继续向下传播 |
| 把底层异常转成业务异常 | `onErrorMap(ex -> new ServiceException("...", ex))` | 保留 `cause` 方便排查 |
| 出错当作正常结束 | `onErrorComplete()` | 慎用，调用方看不到失败 |
| 重试有限次 | `retryWhen(Retry.max(2))` | 最多重试 2 次，共尝试 3 次；耗尽后抛 `RetryExhaustedException`，`cause` 是最后一次异常 |
| 指数退避重试 | `retryWhen(Retry.backoff(3, Duration.ofMillis(100)))` | 可继续 `.maxBackoff(...)`、`.jitter(...)`、`.filter(...)` |
| 超时 | `timeout(Duration.ofMillis(200))` | 超时发 `TimeoutException` |
| 超时后降级 | `timeout(Duration.ofMillis(200), Mono.just("fallback"))` | 没有降级就用 `onErrorResume` 接住超时 |
| 错误时副作用 | `doOnError(ex -> log.warn(...))` | 不能替代处理，错误仍会继续传 |

注意：

- `retry()` 无参版本会**无限重试**，生产代码里应使用带上限的 `retryWhen(Retry.max(n))` 或 `retry(n)`，并考虑退避。
- `onErrorResume` 里如果再返回一个会失败的流，错误会继续传播；必要时给备用流也加降级。
- 错误是终止信号。一旦 `onError` 到达下游，这条流就结束了，不会再收到后面的 `onNext`。

## 6. 线程与调度器

| 需求 | 写法 | 说明 |
|---|---|---|
| 切换下游执行线程 | `.publishOn(Schedulers.parallel())` | 从这里开始的**下游算子**在该调度器上执行 |
| 改变订阅/上游执行线程 | `.subscribeOn(Schedulers.boundedElastic())` | 影响订阅动作及它**上游**的算子；放在链中间也是影响上游 |
| 包装阻塞调用 | `Mono.fromCallable(() -> blockingCall()).subscribeOn(Schedulers.boundedElastic())` | JDBC、传统 HTTP 客户端、文件 IO 等 |
| 并发调用多个异步/阻塞任务 | `.flatMap(v -> call(v).subscribeOn(Schedulers.boundedElastic()), 8)` | 用第二个参数限制并发数，避免打满 |
| 把计算分到多核并行 | `flux.parallel().runOn(Schedulers.parallel()).sequential()` | `parallel()` 只做标记，`runOn` 才分配线程；最后常接 `sequential()` 回到顺序流 |

`Schedulers` 常用工厂：

| 工厂 | 适合 | 不要用来 |
|---|---|---|
| `Schedulers.parallel()` | CPU 密集型、非阻塞计算 | 阻塞调用、`Thread.sleep`、JDBC |
| `Schedulers.boundedElastic()` | 阻塞/遗留代码的隔离池 | 大量无界阻塞任务压满队列 |
| `Schedulers.single()` | 需要单线程顺序执行的任务 | 高吞吐场景 |
| `Schedulers.immediate()` | 当前线程直接执行（测试/特殊场景） | 误以为它能切线程 |
| `Schedulers.newSingle("name")` | 测试里需要可控、可命名、可 `dispose()` 的线程 | 生产里随意新建不释放 |

组合记忆：

```java
Flux.just("A")
    .map(step1)                              // 订阅线程
    .subscribeOn(Schedulers.boundedElastic())// step1 改到 boundedElastic
    .map(step2)                              // 仍在 boundedElastic（subscribeOn 的上游执行链）
    .publishOn(Schedulers.parallel())        // 从这里切换
    .map(step3);                             // 在 parallel 上
```

## 7. 背压

Reactive Streams 的规则：下游通过 `Subscription.request(n)` 告诉上游自己还能接收多少个元素；下游也可以 `cancel()`。

| 场景 | 写法 | 说明 |
|---|---|---|
| 测试按需请求 | `StepVerifier.create(source, 0).thenRequest(2).expectNext(1, 2)...` | 第二个参数是初始请求量，0 表示先不请求 |
| 手写按需订阅者 | 继承 `BaseSubscriber<T>`，在 `hookOnSubscribe` 里 `request(n)` | 观察 `hookOnNext` 里何时再请求 |
| 限制向上游的请求粒度 | `limitRate(32)` | 用预取和补充机制平滑上游突发，具体补充比例见 Javadoc |
| 缓冲，容量无限 | `onBackpressureBuffer()` | 有内存耗尽风险，只适合确定速率可控或有界的场景 |
| 缓冲，容量有限，溢出报错 | `onBackpressureBuffer(2)` | 溢出错误**延迟**到已缓冲元素被消费完才发给下游 |
| 缓冲，溢出时丢弃并回调 | `onBackpressureBuffer(2, dropped -> log(...))` | 溢出后源会被取消，错误同样延迟到积压消费完 |
| 自定义溢出策略 | `onBackpressureBuffer(2, dropped -> ..., BufferOverflowStrategy.DROP_OLDEST)` | 另有 `DROP_LATEST`、`ERROR`；`DROP_OLDEST` 保留最新元素 |
| 没有需求就丢弃新元素 | `onBackpressureDrop()` | 可以传入 `Consumer` 观察被丢弃的元素 |
| 没有需求只保留最新一个 | `onBackpressureLatest()` | 中间元素全部被覆盖，有新需求时拿到最新值 |

要点：

- 背压只在发布者遵守 `request(n)` 时生效。`Flux.range`、`Flux.just` 等内置源是遵守的；热推送源或遗留回调桥接可能不遵守，这时才需要 `onBackpressure*` 策略。
- 不要用 `onBackpressureBuffer()` 给无界热流“打补丁”，优先从源头限流或使用有界缓冲并定义溢出策略。
- 第 5 课的 `BackpressureLesson` 用了一个故意不遵守需求的 `Publisher` 来演示溢出策略。

## 8. 热流与多播

| 需求 | 写法 | 说明 |
|---|---|---|
| 手动推送热流 | `Sinks.many().multicast().onBackpressureBuffer()` | 广播给当前订阅者；`tryEmitNext/Complete/Error` 返回 `EmitResult`，**要检查结果**（如 `FAIL_OVERFLOW`、`FAIL_ZERO_SUBSCRIBER`） |
| 单订阅者热流 | `Sinks.many().unicast().onBackpressureBuffer()` | 只允许一个订阅者，无订阅者时缓冲 |
| 带重放的 Sink | `Sinks.many().replay().limit(2)` | 新订阅者收到最近 2 个；`replay().all()` 缓存全部 |
| 手动连接的多播 | `ConnectableFlux<T> c = flux.publish(); c.subscribe(...); c.connect();` | `connect()` 之前不订阅上游；可同时连接多个订阅者 |
| 凑够 n 个订阅者自动连接 | `flux.publish().autoConnect(2)` | 返回 `Flux`；不足 2 个订阅者时上游不会被订阅 |
| 按引用计数连接/断开 | `flux.publish().refCount(2)` | 订阅者数量达到阈值时连接，全部取消后断开（后续再达到阈值会重新连接） |
| 缓存最近 n 个给后来者 | `flux.replay(2)` | 返回 `ConnectableFlux`，可 `connect()` / `autoConnect()`；新订阅者先补发缓存 |
| 共享当前订阅，不缓存历史 | `flux.share()` | 近似 `publish().refCount(1)`；所有订阅者结束后再订阅会重新触发冷源 |

热流的核心：**订阅者只能收到订阅之后产生的数据**（有 `replay` / 缓存机制除外）。`share()` 不是缓存，别拿它当本地缓存用。

## 9. 测试（reactor-test）

| 目的 | 写法 |
|---|---|
| 断言完整序列 | `StepVerifier.create(flux).expectNext("a", "b").verifyComplete()` |
| 忽略元素只看完成 | `StepVerifier.create(flux).expectNextCount(3).verifyComplete()` |
| 断言错误类型/消息/内容 | `.expectError(TimeoutException.class)` / `.expectErrorMatches(...)` / `.expectErrorSatisfies(ex -> ...)` |
| 在指定时刻触发动作 | `.then(() -> source.next(1))` / `.thenRequest(2)` |
| 推进虚拟时间 | `.thenAwait(Duration.ofMillis(100))` |
| 提前取消 | `.thenCancel().verify()` |
| 校验订阅时的 Context | `.expectAccessibleContext().hasKey("user").then().verifyComplete()`（需要时可查此 API） |
| 虚拟时间 | `StepVerifier.withVirtualTime(() -> pipeline)`，流水线要在 lambda 内创建 |
| 初始请求量为 0（测试背压） | `StepVerifier.create(publisher, 0).thenRequest(n)...` |
| 手动控制源 | `TestPublisher.create()` / `TestPublisher.createNoncompliant(TestPublisher.Violation.REQUEST_OVERFLOW)` |
| 验证某个发布者是否被订阅 | `PublisherProbe.of(publisher)`（入门阶段了解即可） |

`withVirtualTime` 的边界：它虚拟化 Reactor 调度器（`delayElement`、`Mono.delay`、`timeout`、`interval` 等），对 `Thread.sleep`、真实阻塞调用、外部线程无效。写成 `StepVerifier.withVirtualTime(() -> ...)` 而不是先把可能计时的 `Mono` 建好再传进去。

## 10. Context

| 目的 | 写法 |
|---|---|
| 写入 Context | `.contextWrite(Context.of("user", "alice"))` 或 `.contextWrite(ctx -> ctx.put("traceId", "t-1"))` |
| 读取 Context | `Mono.deferContextual(ctx -> Mono.just(ctx.get("user")))` |
| 合并多个键 | 多次 `contextWrite`，从下游往上游合并 |
| 传播边界 | 只对 `contextWrite` **上游**的算子可见；下游读不到 |

Context 是不可变的，每次 `put` 返回新的 Context；它不跨订阅泄漏，能随 Reactor 线程切换传递，适合放 traceId、租户、用户身份等只读元数据（不要放可变大对象）。

## 11. 常见错误写法与修正

| 错误写法 | 问题 | 修正 |
|---|---|---|
| `parallel()` 里 `Thread.sleep` / JDBC / `.block()` | 占满 CPU 事件线程，拖垮其他任务 | 用非阻塞客户端；阻塞调用放 `boundedElastic()` 并限制并发 |
| 在 `map` 里调用返回 `Mono` 的方法 | 得到 `Mono<Mono<T>>` 或编译不过 | 用 `flatMap` / `concatMap` |
| 期待 `flatMap` 保持顺序 | 内部流完成时间不同，输出乱序 | 用 `concatMap`（串行保序）或 `flatMapSequential`（并发保序） |
| 业务方法里调用 `.subscribe()` 后返回别的值 | 链路脱离控制，WebFlux 拿不到响应，错误也收不到 | 返回 `Mono` / `Flux`，由框架订阅 |
| 把 `share()` 当缓存 | 没有订阅者时不会重放历史 | 需要缓存用 `replay(n)` / `cache(n)` 或显式缓存组件 |
| 不检查 `tryEmitNext` 的返回值 | 溢出/无订阅者时数据静默丢失 | 检查 `EmitResult`，用 `emitNext` 自定义失败处理或改用 `tryEmitNext` + 逻辑 |
| 无参 `.retry()` | 无限重试，可能放大故障 | `retryWhen(Retry.max(n))` 或 `Retry.backoff(...)`，并配合超时/熔断 |
| 在流里放 `null` | Reactor 不允许 `null` 元素，会触发 NPE/错误 | 用 `switchIfEmpty` / `defaultIfEmpty`，不要用 `just(null)` |
| 用 `ThreadLocal` 传 traceId | 线程切换后丢失，且可能串数据 | 用 `Context` + `deferContextual` |
| 生产开 `Hooks.onOperatorDebug()` | 装配时记录栈，开销大 | 只用于开发排查；线上考虑 `reactor-tools` 调试代理 |

## 12. 调试相关

- `.log("name")`：打印 `onSubscribe`、`request`、`onNext`、`onError`、`onComplete`、`cancel`，第 1 课演示里有使用。
- `.checkpoint("说明")`：在异常栈里附加业务标记，开销比全局 debug 小。
- `Hooks.onOperatorDebug()`：给算子装配加栈信息，开发定位用；记得 `Hooks.resetOnOperatorDebug()`，不要在线上长期开启。
- `reactor-tools` 调试代理：通过 JVM agent 做线上可控的调试，进阶再看。
- 遇到异常栈被异步截断：先找 `onError` 的“根因”以及 `RetryExhaustedException` 的 `cause`，再用 `StepVerifier` 把问题缩成最小复现。
