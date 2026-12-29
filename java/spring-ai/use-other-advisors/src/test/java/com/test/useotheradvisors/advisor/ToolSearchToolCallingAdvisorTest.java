package com.test.useotheradvisors.advisor;

import com.test.useotheradvisors.UseOtherAdvisorsApplication;
import com.test.useotheradvisors.model.RecordingChatModel;
import com.test.useotheradvisors.record.RoundObservation;
import com.test.useotheradvisors.tools.OrderTools;
import com.test.useotheradvisors.tools.TimeTools;
import com.test.useotheradvisors.tools.WeatherTools;
import okhttp3.Headers;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okio.Buffer;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.client.advisor.api.MemoryAdvisor;
import org.springframework.ai.chat.client.advisor.toolsearch.ToolSearchToolCallingAdvisor;
import org.springframework.ai.openai.http.okhttp.OpenAiHttpClientBuilderCustomizer;
import org.springframework.ai.tool.toolsearch.index.regex.RegexToolIndex;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(classes = {UseOtherAdvisorsApplication.class, ToolSearchToolCallingAdvisorTest.RawHttpLoggingConfig.class})
public class ToolSearchToolCallingAdvisorTest {

    @Autowired
    private ChatClient chatClient;

    /**
     * 不调用真实模型：验证 ToolSearchToolCallingAdvisor 每轮发给模型的工具集合如何变化。
     * 工具集合（tools）位于请求前缀最前面，第 1 轮和第 2 轮不一样，也就意味着 LLM 的前缀缓存无法复用。
     */
    @Test
    public void testToolListChangesAcrossRounds() {
        RecordingChatModel stubModel = new RecordingChatModel();

        ChatClient client = ChatClient.builder(stubModel)
                .defaultTools(new WeatherTools(), new OrderTools())
                .defaultAdvisors(ToolSearchToolCallingAdvisor.builder()
                        .toolIndex(new RegexToolIndex())
                        .build())
                .build();

        String answer = client.prompt("北京今天天气怎么样？")
                .advisors(a -> a.param(MemoryAdvisor.CONVERSATION_ID, "tool-search-unit-test-session"))
                .call()
                .content();

        assertEquals("北京今天晴，25°C", answer);
        List<List<String>> toolNamesPerCall = stubModel.getToolNamesPerCall();
        assertEquals(3, toolNamesPerCall.size(), "应该经历：搜索工具 -> 调用真实工具 -> 最终回答");

        List<String> firstRoundTools = toolNamesPerCall.get(0);
        List<String> secondRoundTools = toolNamesPerCall.get(1);
        List<String> thirdRoundTools = toolNamesPerCall.get(2);

        System.out.println("第 1 轮 tools = " + firstRoundTools);
        System.out.println("第 2 轮 tools = " + secondRoundTools);
        System.out.println("第 3 轮 tools = " + thirdRoundTools);

        assertEquals(List.of("toolSearchTool"), firstRoundTools, "首轮只应暴露 toolSearchTool");
        assertEquals(2, secondRoundTools.size(), "toolSearchTool 返回后应注入搜到的工具");
        assertTrue(secondRoundTools.contains("toolSearchTool"));
        assertTrue(secondRoundTools.contains("getWeather"));
        assertFalse(secondRoundTools.contains("queryOrder"), "没被搜到的工具不应暴露给模型");

        // 工具集合稳定后（第 2、3 轮相同），后续请求的前缀才可能重新命中缓存
        assertTrue(thirdRoundTools.containsAll(secondRoundTools)
                        && secondRoundTools.containsAll(thirdRoundTools),
                "工具集合稳定后不再变化");
    }

    /**
     * 调用真实模型：同一提示词调用两次，打印每轮请求的工具集合和 usage 中的缓存读数。
     *
     * <p>OpenAI 会把 prompt_tokens_details.cached_tokens 映射到
     * {@link org.springframework.ai.chat.metadata.Usage#getCacheReadInputTokens()}。预期现象：
     * <ul>
     *     <li>第 2 次调用首轮与第 1 次调用首轮前缀相同（tools 都只有 toolSearchTool），可能命中缓存；</li>
     *     <li>调用 toolSearchTool 后的下一轮 tools 多出搜到的工具，前缀在 tools 处就变了，缓存失效；</li>
     *     <li>后续轮次 tools 不再变化时，前缀缓存才可能重新命中。</li>
     * </ul>
     * 注意：prompt cache 是 best-effort，OpenAI 也要求提示词达到最小 token 数，未命中不代表实现有错。
     * 如果使用的是 OpenAI 兼容接口（例如 DeepSeek），需要该接口也返回 cached_tokens，否则这里读到的可能是 null。
     */
    @Test
    public void testToolSearchCalling() {
        PromptCacheRecorderAdvisor recorder = new PromptCacheRecorderAdvisor();

        ChatClient client = chatClient.mutate()
                .defaultSystem(LIVE_TEST_SYSTEM_PROMPT)
                .defaultTools(new WeatherTools(), new OrderTools(), new TimeTools())
                .defaultAdvisors(ToolSearchToolCallingAdvisor.builder()
                        .toolIndex(new RegexToolIndex())
                        .build(), recorder)
                .build();

        for (int i = 1; i <= 2; i++) {
            String answer = client.prompt("请帮我查询北京现在的天气。你必须先调用 toolSearchTool 搜索可用的天气工具，再调用搜到的工具，最后用中文回答。")
                    .advisors(a -> a.param(MemoryAdvisor.CONVERSATION_ID, "prompt-cache-test-session"))
                    .call()
                    .content();
            System.out.println("第 " + i + " 次调用的最终回答: " + answer);
        }

        List<RoundObservation> observations = recorder.getObservations();
        System.out.println("================ Prompt Cache 观测结果 ================");
        for (int i = 0; i < observations.size(); i++) {
            RoundObservation item = observations.get(i);
            System.out.printf("第 %d 轮: tools=%s, promptTokens=%s, completionTokens=%s, cacheReadInputTokens=%s, cacheWriteInputTokens=%s%n",
                    i + 1, item.tools(), item.promptTokens(), item.completionTokens(),
                    item.cacheReadInputTokens(), item.cacheWriteInputTokens());
        }
        System.out.println("======================================================");

        assertFalse(observations.isEmpty(), "至少应该发起一次模型调用");
        assertEquals(List.of("toolSearchTool"), observations.get(0).tools(),
                "首轮只应暴露 toolSearchTool");
        assertTrue(observations.stream().anyMatch(item -> item.tools().size() > 1),
                "模型没有调用 toolSearchTool，未能触发动态工具注入，请调整提示词或更换支持工具调用的模型");
    }

    /**
     * 打印 Spring AI 通过 OkHttp 实际发出的原始 HTTP 请求体与收到的原始 HTTP 响应体（均为 JSON）。
     * 仅作用于当前测试类的 Spring 上下文。
     */
    @TestConfiguration(proxyBeanMethods = false)
    static class RawHttpLoggingConfig {

        private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder().build();

        @Bean
        OpenAiHttpClientBuilderCustomizer rawHttpLoggingCustomizer() {
            return builder -> builder.interceptor(chain -> {
                Request originalRequest = chain.request();
                RequestBody originalBody = originalRequest.body();
                String requestBody = null;
                Request request = originalRequest;
                if (originalBody != null) {
                    Buffer buffer = new Buffer();
                    originalBody.writeTo(buffer);
                    requestBody = buffer.readUtf8();
                    // 用读出的内容重建请求体，避免 one-shot body 被提前消费
                    request = originalRequest.newBuilder()
                            .method(originalRequest.method(), RequestBody.create(requestBody, originalBody.contentType()))
                            .build();
                }

                Map<String, Object> requestJson = new LinkedHashMap<>();
                requestJson.put("method", originalRequest.method());
                requestJson.put("url", originalRequest.url().toString());
                requestJson.put("headers", headersToMap(originalRequest.headers()));
                requestJson.put("body", parseJson(requestBody));
                System.out.println("========== RAW HTTP REQUEST ==========");
                System.out.println(OBJECT_MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(requestJson));

                Response response = chain.proceed(request);
                String responseBody = response.peekBody(Long.MAX_VALUE).string();

                Map<String, Object> responseJson = new LinkedHashMap<>();
                responseJson.put("status", response.code());
                responseJson.put("headers", headersToMap(response.headers()));
                responseJson.put("body", parseJson(responseBody));
                System.out.println("========== RAW HTTP RESPONSE ==========");
                System.out.println(OBJECT_MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(responseJson));
                return response;
            });
        }

        private static Map<String, Object> headersToMap(Headers headers) {
            Map<String, Object> map = new LinkedHashMap<>();
            for (String name : headers.names()) {
                String value = name.equalsIgnoreCase("authorization") || name.equalsIgnoreCase("api-key")
                        ? "***"
                        : String.join(", ", headers.values(name));
                map.put(name, value);
            }
            return map;
        }

        private static Object parseJson(String body) {
            if (body == null || body.isBlank()) {
                return body;
            }
            try {
                return OBJECT_MAPPER.readTree(body);
            } catch (Exception ex) {
                return body;
            }
        }
    }

    private static final String LIVE_TEST_SYSTEM_PROMPT = """
            你是一个用于验证 Prompt Caching 的测试助手。
            当用户询问天气时，你必须先调用 toolSearchTool 搜索可用的天气工具，再调用搜到的工具查询天气，最后用中文简要回答。
            """
            + " This is a stable filler sentence used to make the prompt exceed the minimum token length required by prompt caching. "
            .repeat(60);

}
