package com.test.useotheradvisors.advisor;

import com.test.useotheradvisors.record.RoundObservation;
import org.jspecify.annotations.NonNull;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.core.Ordered;

import java.util.ArrayList;
import java.util.List;

/**
 * 记录每轮模型调用请求里的工具集合以及响应 usage 中的缓存读数。
 * <p>
 * order 位于 ToolCallingAdvisor 之后、ChatModelCallAdvisor 之前，因此每轮工具调用都会经过它。
 */
public class PromptCacheRecorderAdvisor implements CallAdvisor {

    private final List<RoundObservation> observations = new ArrayList<>();

    @Override
    public @NonNull ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        List<String> tools = extractToolNames(request.prompt());
        ChatClientResponse response = chain.nextCall(request);
        Usage usage = response.chatResponse() != null
                ? response.chatResponse().getMetadata().getUsage()
                : null;
        this.observations.add(new RoundObservation(
                tools,
                usage != null ? usage.getPromptTokens() : null,
                usage != null ? usage.getCompletionTokens() : null,
                usage != null ? usage.getCacheReadInputTokens() : null,
                usage != null ? usage.getCacheWriteInputTokens() : null));
        return response;
    }

    @Override
    public @NonNull String getName() {
        return "PromptCacheRecorder";
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE - 100;
    }

    public List<RoundObservation> getObservations() {
        return List.copyOf(this.observations);
    }

    public static List<String> extractToolNames(Prompt prompt) {
        if (prompt.getOptions() instanceof ToolCallingChatOptions options && options.getToolCallbacks() != null) {
            return options.getToolCallbacks().stream()
                    .map(callback -> callback.getToolDefinition().name())
                    .toList();
        }
        return List.of();
    }

}
