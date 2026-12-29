package com.test.useotheradvisors.model;

import org.jspecify.annotations.NonNull;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;

import java.util.ArrayList;
import java.util.List;

/**
 * 测试用 ChatModel，不调用真实模型，固定返回 3 轮响应：
 * 先调用 toolSearchTool 搜索 "weather"，再调用搜到的 getWeather，最后给出最终回答。
 * 同时记录每一轮请求里实际发给模型的工具名称列表。
 */
public class RecordingChatModel implements ChatModel {

    private final List<List<String>> toolNamesPerCall = new ArrayList<>();

    @Override
    public @NonNull ToolCallingChatOptions getOptions() {
        // 必须返回 ToolCallingChatOptions，否则 ChatClient 不会把 defaultTools 放进请求，也不会启用工具调用 Advisor
        return ToolCallingChatOptions.builder().build();
    }

    @Override
    public @NonNull ChatResponse call(@NonNull Prompt prompt) {
        this.toolNamesPerCall.add(extractToolNames(prompt));
        int round = this.toolNamesPerCall.size();
        if (round == 1) {
            return responseWithToolCall("call-search-1", "toolSearchTool", "{\"query\":\"weather\"}");
        }
        if (round == 2) {
            return responseWithToolCall("call-weather-1", "getWeather", "{\"city\":\"Beijing\"}");
        }
        return new ChatResponse(List.of(new Generation(new AssistantMessage("北京今天晴，25°C"))));
    }

    public List<List<String>> getToolNamesPerCall() {
        return List.copyOf(this.toolNamesPerCall);
    }

    private static ChatResponse responseWithToolCall(String id, String toolName, String arguments) {
        AssistantMessage message = AssistantMessage.builder()
                .content("")
                .toolCalls(List.of(new AssistantMessage.ToolCall(id, "function", toolName, arguments)))
                .build();
        return new ChatResponse(List.of(new Generation(message)));
    }

    private static List<String> extractToolNames(Prompt prompt) {
        if (prompt.getOptions() instanceof ToolCallingChatOptions options && options.getToolCallbacks() != null) {
            return options.getToolCallbacks().stream()
                    .map(callback -> callback.getToolDefinition().name())
                    .toList();
        }
        return List.of();
    }

}
