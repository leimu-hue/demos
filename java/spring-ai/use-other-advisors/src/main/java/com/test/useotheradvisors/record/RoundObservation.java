package com.test.useotheradvisors.record;

import java.util.List;

/**
 * 记录某一轮模型调用的工具集合与 token 使用情况，用于观察 Prompt Cache 命中情况。
 */
public record RoundObservation(List<String> tools, Integer promptTokens, Integer completionTokens,
                               Long cacheReadInputTokens, Long cacheWriteInputTokens) {
}
