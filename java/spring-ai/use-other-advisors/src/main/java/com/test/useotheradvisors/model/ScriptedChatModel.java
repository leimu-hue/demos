package com.test.useotheradvisors.model;

import org.jspecify.annotations.NonNull;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import reactor.core.publisher.Flux;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Queue;
import java.util.function.Supplier;

/**
 * 测试用 ChatModel：按脚本顺序返回预设响应，并记录每次模型调用收到的消息与选项。
 * <p>
 * 相比 {@link RecordingChatModel}（固定返回工具搜索场景的三轮响应），
 * 这个类支持按需编排纯文本回复、带工具调用的回复、空助手消息，以及流式调用，
 * 方便在 SessionAdvisor 的测试里覆盖多轮对话、工具循环、会话压缩、流式等场景。
 */
public class ScriptedChatModel implements ChatModel {

    private final Queue<Supplier<ChatResponse>> script = new ArrayDeque<>();

    private final List<List<Message>> requests = Collections.synchronizedList(new ArrayList<>());

    private final List<ChatOptions> requestOptions = Collections.synchronizedList(new ArrayList<>());
    /**
     * 用若干条纯文本回复创建脚本模型，按顺序依次返回。
     */
    public static ScriptedChatModel of(String... replies) {
        ScriptedChatModel model = new ScriptedChatModel();
        for (String reply : replies) {
            model.thenReply(reply);
        }
        return model;
    }

    /**
     * 追加一轮纯文本回复。
     */
    public ScriptedChatModel thenReply(String text) {
        this.script.add(() -> new ChatResponse(List.of(new Generation(new AssistantMessage(text)))));
        return this;
    }

    /**
     * 追加一轮空的助手消息（没有文本、没有工具调用），用于验证默认的 MessageFilter 会跳过它。
     */
    public ScriptedChatModel thenEmptyAssistantMessage() {
        this.script.add(() -> new ChatResponse(List.of(new Generation(new AssistantMessage("")))));
        return this;
    }

    /**
     * 追加一轮工具调用回复，显式指定工具调用 id。
     */
    public ScriptedChatModel thenToolCall(String id, String toolName, String arguments) {
        this.script.add(() -> {
            AssistantMessage message = AssistantMessage.builder()
                    .content("")
                    .toolCalls(List.of(new AssistantMessage.ToolCall(id, "function", toolName, arguments)))
                    .build();
            return new ChatResponse(List.of(new Generation(message)));
        });
        return this;
    }

    @Override
    public @NonNull ToolCallingChatOptions getOptions() {
        // 必须返回 ToolCallingChatOptions，ChatClient 才会启用工具调用循环并注入 defaultTools
        return ToolCallingChatOptions.builder().build();
    }

    @Override
    public @NonNull ChatResponse call(@NonNull Prompt prompt) {
        recordRequest(prompt);
        Supplier<ChatResponse> next = this.script.poll();
        if (next == null) {
            throw new IllegalStateException("ScriptedChatModel 的脚本已经用完，但模型又被调用了一次");
        }
        return next.get();
    }

    @Override
    public @NonNull Flux<ChatResponse> stream(@NonNull Prompt prompt) {
        // 单块流式响应，让 SessionMemoryAdvisor 的 adviseStream 路径也能用同一个脚本模型验证
        return Flux.defer(() -> Flux.just(call(prompt)));
    }

    private void recordRequest(Prompt prompt) {
        this.requests.add(List.copyOf(prompt.getInstructions()));
        this.requestOptions.add(prompt.getOptions());
    }

    /**
     * 每次模型调用收到的消息列表（按调用顺序）。
     */
    public List<List<Message>> getRequests() {
        return List.copyOf(this.requests);
    }

    /**
     * 每次模型调用收到的 ChatOptions（按调用顺序），可用于检查 toolContext 等设置。
     */
    public List<ChatOptions> getRequestOptions() {
        return List.copyOf(this.requestOptions);
    }

}
