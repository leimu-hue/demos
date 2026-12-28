package com.test.testuseadvisor.advisor;

import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.core.Ordered;
import org.springframework.util.Assert;
import reactor.core.publisher.Flux;

/**
 * 统计并输出模型调用消耗的 token，同时支持同步调用与流式调用。
 */
public class TokenUsageAdvisor implements CallAdvisor, StreamAdvisor {

    private static final Logger log = LoggerFactory.getLogger(TokenUsageAdvisor.class);

    @Override
    public @NonNull ChatClientResponse adviseCall(@NonNull ChatClientRequest chatClientRequest,
                                                  @NonNull CallAdvisorChain callAdvisorChain) {
        ChatClientResponse chatClientResponse = callAdvisorChain.nextCall(chatClientRequest);
        logUsage(extractUsage(chatClientResponse));
        return chatClientResponse;
    }

    @Override
    public @NonNull Flux<ChatClientResponse> adviseStream(@NonNull ChatClientRequest chatClientRequest,
                                                          @NonNull StreamAdvisorChain streamAdvisorChain) {
        Assert.notNull(chatClientRequest, "chatClientRequest cannot be null");
        Assert.notNull(streamAdvisorChain, "streamAdvisorChain cannot be null");

        return Flux.defer(() -> {
            // 流式响应只有部分 chunk 携带 usage，需要在整个流结束后汇总输出
            UsageCollector usageCollector = new UsageCollector();
            return streamAdvisorChain.nextStream(chatClientRequest)
                    .doOnNext(response -> usageCollector.add(extractUsage(response)))
                    .doOnComplete(() -> logUsage(usageCollector.toUsage()));
        });
    }

    private void logUsage(Usage usage) {
        if (usage == null || isEmpty(usage)) {
            return;
        }
        log.info("Token usage - promptTokens: {}, completionTokens: {}, totalTokens: {}, "
                        + "cacheReadInputTokens: {}, cacheWriteInputTokens: {}",
                usage.getPromptTokens(),
                usage.getCompletionTokens(),
                usage.getTotalTokens(),
                usage.getCacheReadInputTokens(),
                usage.getCacheWriteInputTokens());
    }

    private static Usage extractUsage(ChatClientResponse chatClientResponse) {
        if (chatClientResponse == null) {
            return null;
        }
        ChatResponse chatResponse = chatClientResponse.chatResponse();
        if (chatResponse == null) {
            return null;
        }
        return chatResponse.getMetadata().getUsage();
    }

    private static boolean isEmpty(Usage usage) {
        return defaultZero(Long.valueOf(usage.getPromptTokens())) == 0
                && defaultZero(Long.valueOf(usage.getCompletionTokens())) == 0
                && defaultZero(Long.valueOf(usage.getTotalTokens())) == 0
                && defaultZero(usage.getCacheReadInputTokens()) == 0L
                && defaultZero(usage.getCacheWriteInputTokens()) == 0L;
    }

    private static long defaultZero(Long value) {
        return value != null ? value : 0L;
    }

    /**
     * 汇总流式响应中的 token 用量。多数模型只在最后一个 chunk 返回完整用量，
     * 也有部分模型会分多次返回，因此字段取最后一次有效值。
     */
    private static final class UsageCollector {

        private Integer promptTokens;

        private Integer completionTokens;

        private Integer totalTokens;

        private Long cacheReadInputTokens;

        private Long cacheWriteInputTokens;

        private void add(Usage usage) {
            if (usage == null || isEmpty(usage)) {
                return;
            }
            this.promptTokens = pick(usage.getPromptTokens(), this.promptTokens);
            this.completionTokens = pick(usage.getCompletionTokens(), this.completionTokens);
            this.totalTokens = pick(usage.getTotalTokens(), this.totalTokens);
            this.cacheReadInputTokens = pick(usage.getCacheReadInputTokens(), this.cacheReadInputTokens);
            this.cacheWriteInputTokens = pick(usage.getCacheWriteInputTokens(), this.cacheWriteInputTokens);
        }

        private Usage toUsage() {
            if (this.promptTokens == null && this.completionTokens == null && this.totalTokens == null
                    && this.cacheReadInputTokens == null && this.cacheWriteInputTokens == null) {
                return null;
            }
            Integer total = this.totalTokens;
            if ((total == null || total == 0) && this.promptTokens != null && this.completionTokens != null) {
                total = this.promptTokens + this.completionTokens;
            }
            return new DefaultUsage(this.promptTokens, this.completionTokens, total, null,
                    this.cacheReadInputTokens, this.cacheWriteInputTokens);
        }

        private Integer pick(Integer current, Integer previous) {
            return current != null && current > 0 ? current : previous;
        }

        private Long pick(Long current, Long previous) {
            return current != null && current > 0 ? current : previous;
        }
    }

    @Override
    public @NonNull String getName() {
        return this.getClass().getSimpleName();
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 400;
    }
}
