package com.example.reactor.support;

/**
 * 演示用的极简控制台输出工具，避免每课重复拼接输出格式。
 */
public final class DemoLog {

    private DemoLog() {
    }

    /**
     * 打印一个课程小节标题。
     *
     * @param title 小节标题
     */
    public static void section(String title) {
        System.out.println(System.lineSeparator() + "--- " + title + " ---");
    }

    /**
     * 打印一行普通说明。
     *
     * @param message 说明文本
     */
    public static void line(String message) {
        System.out.println(message);
    }

    /**
     * 打印一次信号或标签值，例如 {@code [订阅者A] 1}。
     *
     * @param label 标签
     * @param value 信号值
     */
    public static void signal(String label, Object value) {
        System.out.println("[" + label + "] " + value);
    }
}
