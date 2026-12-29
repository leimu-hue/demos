package com.example.reactor;

import com.example.reactor.backpressure.BackpressureLesson;
import com.example.reactor.basics.BasicsLesson;
import com.example.reactor.capstone.CapstoneLesson;
import com.example.reactor.context.ContextLesson;
import com.example.reactor.errors.ErrorHandlingLesson;
import com.example.reactor.hot.HotPublisherLesson;
import com.example.reactor.operators.OperatorsLesson;
import com.example.reactor.schedulers.SchedulersLesson;

/**
 * 学习入口：无参数时打印课表，有参数时运行对应课程演示。
 *
 * <p>命令示例：{@code mvn -q compile exec:java "-Dexec.args=2"}
 */
public final class ReactorLearningApp {

    private ReactorLearningApp() {
    }

    /**
     * 根据第一个命令行参数运行对应课程。
     *
     * @param args 课号（1-8）；为空或无法识别时打印使用说明
     */
    public static void main(String[] args) {
        if (args.length == 0) {
            printUsage();
            return;
        }
        switch (args[0]) {
            case "1" -> BasicsLesson.run();
            case "2" -> OperatorsLesson.run();
            case "3" -> SchedulersLesson.run();
            case "4" -> ErrorHandlingLesson.run();
            case "5" -> BackpressureLesson.run();
            case "6" -> HotPublisherLesson.run();
            case "7" -> ContextLesson.run();
            case "8" -> CapstoneLesson.run();
            default -> printUsage();
        }
    }

    private static void printUsage() {
        System.out.println("""
            Project Reactor 渐进式学习项目

            用法：mvn -q compile exec:java "-Dexec.args=<课号>"

              1  基础：Flux、Mono、惰性与冷流
              2  算子：map / flatMap / concatMap / switchMap / zip
              3  调度：publishOn、subscribeOn、boundedElastic
              4  错误：onErrorReturn / onErrorResume / retryWhen / timeout
              5  背压：request(n)、onBackpressureBuffer / Drop / Latest
              6  热流：Sink、ConnectableFlux、replay、share
              7  上下文：Context 的传播方向
              8  综合：可降级的异步报价流水线

            学习路线与资料：README.md
            算子速查：docs/CHEATSHEET.md
            运行全部测试：mvn test
            """);
    }
}
