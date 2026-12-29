# Project Reactor 渐进式学习项目

一个可以直接运行、边跑边改的 Project Reactor 入门工程：**7 节核心课 + 1 个综合流水线**。

这里说的“流式”是 Reactive Streams 的异步非阻塞数据流，不是 Java `Stream`（同步、拉取式、一次性），也不是 Kafka 这类消息队列。项目不引入 Spring，先把 `Flux` / `Mono`、算子、线程、错误、背压这些基础打牢，再去学 WebFlux 会顺很多。

## 先跑起来

环境要求：JDK 21+、Maven 3.9+（首次运行需要联网下载依赖）。

```powershell
cd D:\custom_project\ai-project\demos\reactor

# 1. 跑全部测试（57 个，既是回归测试也是可执行的笔记）
mvn test

# 2. 运行某一课演示（PowerShell 建议这样写）
mvn -q compile exec:java "-Dexec.args=1"

# 不带参数会打印课表
mvn -q compile exec:java
```

在 Git Bash / Linux / macOS 上把最后一条换成 `mvn -q compile exec:java -Dexec.args="1"` 即可。

只跑某一课的测试：

```powershell
mvn -q test "-Dtest=OperatorsLessonTest"
```

在 IntelliJ IDEA 里：打开 `pom.xml` 作为 Maven 项目，等待依赖下载完成；运行 `ReactorLearningApp`，在 Program arguments 里填课号 `1`–`8`；测试类可以直接点绿色三角运行。

> 如果看到 `sun.misc.Unsafe` 相关警告，那是 Maven 3.9 在 JDK 25 上运行时的自身输出，与本项目代码无关，可以忽略。

## 课程表

| 课号 | 主题 | 你会学到 | 演示 | 测试 |
|---|---|---|---|---|
| 1 | 基础模型 | `Flux` 0..N / `Mono` 0..1、订阅前不执行、`defer` / `fromCallable`、`generate`、冷流每个订阅者独立 | `BasicsLesson` | `BasicsLessonTest`（9） |
| 2 | 常用算子 | `map` / `filter`、`flatMap` / `concatMap` / `switchMap`、`zip` / `concat` / `merge`、`buffer` / `scan` / `reduce` / `distinct` / `take` | `OperatorsLesson` | `OperatorsLessonTest`（11） |
| 3 | 调度与线程 | `subscribeOn` vs `publishOn`、`boundedElastic` / `parallel`、包装阻塞调用、`flatMap` 并发 | `SchedulersLesson` | `SchedulersLessonTest`（3） |
| 4 | 错误处理 | `onErrorReturn` / `onErrorResume` / `onErrorMap`、`retryWhen(Retry.max(...))`、`timeout` 降级、重试耗尽异常 | `ErrorHandlingLesson` | `ErrorHandlingLessonTest`（8） |
| 5 | 背压 | `request(n)`、`BaseSubscriber`、`onBackpressureBuffer` / `Drop` / `Latest`、`DROP_OLDEST` 策略、溢出错误何时到达 | `BackpressureLesson` | `BackpressureLessonTest`（5） |
| 6 | 热流与多播 | `Sinks.Many`、`publish().connect()`、`autoConnect`、`replay(n)`、`share()`、热流为什么会错过历史 | `HotPublisherLesson` | `HotPublisherLessonTest`（5） |
| 7 | Context | `contextWrite` 向上游传播、下游不可见、链式合并、不跨订阅泄漏、跨线程传递 | `ContextLesson` | `ContextLessonTest`（5） |
| 8 | 综合流水线 | 把 `flatMap` 并发、`timeout`、`retryWhen`、`onErrorResume` 降级组合成可测试的 `QuotePipeline` | `CapstoneLesson` | `QuotePipelineTest`（11） |

演示类都在 `src/main/java/com/example/reactor/` 下，测试类在 `src/test/java/com/example/reactor/` 下同名镜像包里。

## 建议的学习方式

每一课都按这个顺序走，不要只看不写：

1. **先猜再跑**：看演示小节标题，先想一下输出顺序或线程名，再运行 `mvn -q compile exec:java "-Dexec.args=N"` 对答案。
2. **读源码**：打开对应的 `*Lesson.java`，把每个算子的位置和注释对上。
3. **改坏再看**：手动改一个地方再运行，例如把 `flatMap` 改成 `concatMap`、删掉 `publishOn`、把 `replay(2)` 改成 `replay()`、把 `onErrorResume` 改成 `onErrorMap`。观察输出怎么变，比背 API 有用。
4. **读测试**：打开对应的 `*LessonTest.java`。测试方法名就是一份行为清单；`StepVerifier` 的用法也顺便学会了。
5. **做练习**：合上代码，完成下面“练习”里对应的一题，并自己补一个测试。

看每个算子时问三个问题：它怎么处理 `onNext` / `onError` / `onComplete`？它改变线程吗？它怎么对待下游的 `request(n)`？

## 核心模型（先记住这 8 条）

1. **没有订阅，什么都不会发生。** `Flux.just(...)`、`Mono.fromCallable(...)` 只是组装流水线；`subscribe()` 才真正触发。冷流的每个订阅者都会重新走一遍。
2. **`Flux` 是 0..N，`Mono` 是 0..1。** 算子返回新的发布者，不修改上游；类型会随基数变化，例如 `Flux.count()` 返回 `Mono<Long>`。
3. **`flatMap` / `concatMap` / `switchMap` 不是一回事。** `flatMap` 并发订阅内部流，完成顺序不保证；`concatMap` 排队保序；`switchMap` 只保留最新内部流，旧的会被取消。
4. **`subscribeOn` 管上游，`publishOn` 管下游。** `subscribeOn` 影响订阅和它上游的执行线程；`publishOn` 从它所在位置开始切换下游线程。阻塞代码放 `Schedulers.boundedElastic()`，别占 `Schedulers.parallel()`。
5. **错误是终止信号。** 用 `onErrorReturn` / `onErrorResume` 降级，用 `onErrorMap` 翻译异常，用 `retryWhen(Retry...)` 重试，用 `timeout` 限制等待。`Retry.max(n)` 耗尽后会抛 `RetryExhaustedException`，原始异常在 `cause` 里。
6. **背压是下游的 `request(n)`。** 规范发布者会按需发送；对不遵守背压的推送源，用 `onBackpressureBuffer` / `Drop` / `Latest` 保护下游。`onBackpressureBuffer(2)` 的溢出错误会等已缓冲元素消费完才到达。
7. **热流共享一次生产过程。** 后来订阅的人收不到之前的数据；`publish().connect()` 手动连接，`autoConnect(n)` 凑够订阅者再连，`replay(n)` 缓存最近 n 个，`share()` 共享当前订阅但不缓存历史。
8. **Context 从下游往上游传，而且只影响上游。** `contextWrite` 对写在它后面的算子（下游）不可见；它不可变、不跨订阅泄漏，能跨线程保存，可以替代 `ThreadLocal` 传 traceId / 用户信息。

另外：`.block()` / `.blockLast()` 只应出现在程序边界或演示里，业务链路中保持非阻塞；`.subscribe()` 也一样，WebFlux 等框架会替你调用。

## 推荐学习路线：先看什么，再看什么

主线是 **官方 Reference Guide → 本项目的课和测试 → 官方动手练习 → 回官方文档查漏**。

| 阶段 | 先读官方文档（中文为说明，链接为原文） | 配合本项目的课 | 学完应该能回答 |
|---|---|---|---|
| 0. 建立概念 | [Getting Started](https://projectreactor.io/docs/core/release/reference/gettingStarted.html)、[Introduction to Reactive Programming](https://projectreactor.io/docs/core/release/reference/reactiveProgramming.html) | 先跑第 1 课 | 为什么说 Reactor 是“惰性”的？背压要解决什么问题？ |
| 1. 类型与创建 | [Flux](https://projectreactor.io/docs/core/release/reference/coreFeatures/flux.html)、[Mono](https://projectreactor.io/docs/core/release/reference/coreFeatures/mono.html)、[Simple Ways to Create and Subscribe](https://projectreactor.io/docs/core/release/reference/coreFeatures/simple-ways-to-create-a-flux-or-mono-and-subscribe-to-it.html)、[Programmatically Creating a Sequence](https://projectreactor.io/docs/core/release/reference/coreFeatures/programmatically-creating-sequence.html) | 第 1 课 + 测试 | 冷流和热流的区别？`defer` 和 `just` 的区别？ |
| 2. 算子 | [Which operator do I need?](https://projectreactor.io/docs/core/release/reference/apdx-operatorChoice.html)、[How to read marble diagrams](https://projectreactor.io/docs/core/release/reference/apdx-howtoReadMarbles.html)、[Reactor Core Javadoc](https://projectreactor.io/docs/core/release/api/) | 第 2 课 + 测试；配合官方动手练习 | 给定场景该选 `flatMap`、`concatMap` 还是 `switchMap`？ |
| 3. 线程 | [Threading and Schedulers](https://projectreactor.io/docs/core/release/reference/coreFeatures/schedulers.html) | 第 3 课 + 测试 | `publishOn` 和 `subscribeOn` 分别影响哪一段？阻塞代码放哪个调度器？ |
| 4. 错误 | [Handling Errors](https://projectreactor.io/docs/core/release/reference/coreFeatures/error-handling.html) | 第 4 课 + 测试 | 什么时候返回默认值，什么时候切备用流，什么时候重试/超时？ |
| 5. 背压 | [Introduction to Reactive Programming](https://projectreactor.io/docs/core/release/reference/reactiveProgramming.html) 的背压部分、[Reactive Streams 规范](https://www.reactive-streams.org/) | 第 5 课 + 测试 | `request(n)` 怎么流转？缓冲区溢出时错误何时被下游看到？ |
| 6. 测试 | [Testing](https://projectreactor.io/docs/core/release/reference/testing.html) | 所有 `*LessonTest`，重点看第 2、4、8 课 | 怎么用 `StepVerifier` 断言信号？虚拟时间什么时候用？ |
| 7. 热流与 Sink | [Sinks](https://projectreactor.io/docs/core/release/reference/coreFeatures/sinks.html)、[Hot vs Cold](https://projectreactor.io/docs/core/release/reference/advancedFeatures/reactor-hotCold.html)、[ConnectableFlux](https://projectreactor.io/docs/core/release/reference/advancedFeatures/advanced-broadcast-multiple-subscribers-connectableflux.html) | 第 6 课 + 测试 | `publish`、`replay`、`share`、`autoConnect` 各自适合什么场景？ |
| 8. Context | [Adding a Context to a Reactive Sequence](https://projectreactor.io/docs/core/release/reference/advancedFeatures/context.html) | 第 7 课 + 测试 | 为什么 `contextWrite` 下游读不到？为什么不能用 `ThreadLocal`？ |
| 9. 综合与调试 | [Debugging Reactor](https://projectreactor.io/docs/core/release/reference/debugging.html)、[FAQ, Best Practices, and "How do I…?"](https://projectreactor.io/docs/core/release/reference/faq.html) | 第 8 课 + 自己扩展 `QuotePipeline` | 一条链里某个算子出问题，怎么定位？ |

### 文档之外，值得做的练习

- **官方动手练习（免费）**：[Lite Rx API Hands On](https://tech.io/playgrounds/929/reactive-programming-with-reactor-3) —— 从 `Flux` 创建到组合、背压、错误处理，正好和本项目的 1–6 课互补。内容基于较早的 Reactor 3 版本，核心 API 现在仍然适用。
- **进阶练习**：[Practical Reactor workshop](https://github.com/schananas/practical-reactor) —— 100 多道小练习，偏“给一个业务场景，用 Reactor 写出来”。部分题目的依赖版本较老，建议先只跟着写代码、按需调整依赖。
- **文章**：[Reactor By Example（InfoQ）](https://www.infoq.com/articles/reactor-by-example) —— 用大量例子串起 `Flux` / `Mono` 常用操作，适合当第二遍复习材料。
- **官方资料索引**：[Project Reactor Learn](https://projectreactor.io/learn) 和 [reactor-core GitHub](https://github.com/reactor/reactor-core)。对某个算子行为拿不准时，直接看 `reactor-core/src/test/java/reactor/core/publisher/` 下对应算子的测试，比搜博客更可靠。
- **想深入原理**：[Flight of the Flux（Simon Baslé 的幻灯片）](https://speakerdeck.com/simonbasle/flight-of-the-flux) 讲组装期和订阅期的区别；[Advanced Reactive Java](https://akarnokd.blogspot.com/) 会讲到更多流式协议的实现细节。

### 学完 Reactor 之后

- 往框架走：读 [Spring WebFlux 参考文档](https://docs.spring.io/spring-framework/reference/web/webflux.html)，然后用 `WebClient` + `RouterFunction` 写一个返回 `Flux` / `Mono` 的小接口，体会“Controller 只负责返回发布者，由框架订阅”。
- 往数据访问走：了解 Spring Data R2DBC、Reactive Redis / MongoDB，注意阻塞式 JDBC 不要直接放进事件循环。
- 往调试和生产走：了解 Reactor 的 `Hooks.onOperatorDebug()`（开发排查用，开销大）和 `reactor-tools` 调试代理，以及 `Micrometer` 指标。

## 练习（合上代码再做）

1. **第 1 课**：写一个 `Flux<Integer>`，只有在订阅时才记录时间或自增计数器；订阅两次，用 `StepVerifier` 断言两次都收到完整序列，并且计数为 2。再对比 `Flux.just` 和 `Flux.defer`。
2. **第 2 课**：用 `concatMap` 重写第 2 课的 `flatMap` 演示，保持输入顺序；再用 `flatMap` 调用两个有延迟的 `Mono`，猜输出顺序，然后用 `StepVerifier.withVirtualTime` 验证。想一下：如果业务要求“下单后按顺序调用库存、优惠、支付三个服务”，该用哪个？
3. **第 3 课**：写一个阻塞 50ms 的方法，用 `Mono.fromCallable(...).subscribeOn(Schedulers.boundedElastic())` 包起来；再加一个 `publishOn(Schedulers.parallel())` 和两个 `map`，打印每一步线程名。把 `boundedElastic` 换成 `parallel` 想想为什么是错的。
4. **第 4 课**：给 `QuotePipeline` 把 `Retry.max(1)` 换成 `Retry.backoff(2, Duration.ofMillis(50))`，并用 `StepVerifier.withVirtualTime` 测试；再试 `onErrorResume` 只对某一种异常生效，其他异常继续向上抛。
5. **第 5 课**：在 `BackpressureLessonTest` 里补一个 `BufferOverflowStrategy.DROP_LATEST` 的测试，对比 `DROP_OLDEST`、`DROP_LATEST`、`ERROR` 三种策略。再用 `BaseSubscriber` 手写一个“每次 `onNext` 只 `request(1)`”的订阅者。
6. **第 6 课**：把 `replay(2)` 改成 `replay()` 再跑，观察新订阅者收到什么；把 `autoConnect(2)` 改成 `autoConnect(1)`，观察第一个订阅者订阅后上游什么时候被触发；用 `Sinks.many().unicast().onBackpressureBuffer()` 做一个单订阅者热流。
7. **第 7 课**：在 Context 里加入 `traceId`，在 `flatMap` 嵌套两层后读取它；再测试一次：同一个带 `contextWrite` 的 `Mono`，和另一个不带 `contextWrite` 的订阅之间不会串数据。
8. **第 8 课**：给 `QuotePipeline` 加一个 `quoteSummary(List<String> orderIds, int concurrency)` 方法，返回 `Mono<QuoteSummary>`（例如总数、降级数、总金额）；再想一想，为什么流里通常用 `switchIfEmpty` / `defaultIfEmpty` 处理空结果，而不是把 `Optional` 塞进 `Mono`。

## 项目结构

```text
reactor/
├── pom.xml
├── README.md
├── docs/
│   └── CHEATSHEET.md                      # 算子与用法速查
└── src/
    ├── main/
    │   ├── java/com/example/reactor/
    │   │   ├── ReactorLearningApp.java    # 课表与演示入口
    │   │   ├── support/DemoLog.java
    │   │   ├── basics/BasicsLesson.java
    │   │   ├── operators/OperatorsLesson.java
    │   │   ├── schedulers/SchedulersLesson.java
    │   │   ├── errors/ErrorHandlingLesson.java
    │   │   ├── backpressure/BackpressureLesson.java
    │   │   ├── hot/HotPublisherLesson.java
    │   │   ├── context/ContextLesson.java
    │   │   └── capstone/
    │   │       ├── CapstoneLesson.java
    │   │       ├── Quote.java
    │   │       └── QuotePipeline.java
    │   └── resources/logback.xml
    └── test/java/com/example/reactor/
        ├── basics/BasicsLessonTest.java
        ├── operators/OperatorsLessonTest.java
        ├── schedulers/SchedulersLessonTest.java
        ├── errors/ErrorHandlingLessonTest.java
        ├── backpressure/BackpressureLessonTest.java
        ├── hot/HotPublisherLessonTest.java
        ├── context/ContextLessonTest.java
        └── capstone/QuotePipelineTest.java
```

## 版本说明

- 验证日期：2026-12-29。
- Reactor BOM `2026.0.1`，对应 `reactor-core` / `reactor-test` `3.9.1`（来自 [Project Reactor Documentation](https://projectreactor.io/docs) 与 Maven Central 元数据）。
- 编译目标 Java 21，本机用 JDK 25 运行；Maven 3.9.11。
- 测试：JUnit 6.1.3、AssertJ 3.27.7、Reactor Test 的 `StepVerifier` / `TestPublisher`；日志：Logback 1.6.10。
- 初始测试数 57，`mvn test` 全部通过。`StepVerifier.withVirtualTime` 用在延时、超时、重试相关的测试里，避免真实等待。

更完整的算子清单和常用写法见 [docs/CHEATSHEET.md](docs/CHEATSHEET.md)。
