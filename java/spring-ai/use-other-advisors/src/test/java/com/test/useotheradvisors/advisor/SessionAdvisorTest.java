package com.test.useotheradvisors.advisor;

import com.test.useotheradvisors.model.ScriptedChatModel;
import com.test.useotheradvisors.tools.DirectTools;
import com.test.useotheradvisors.tools.WeatherTools;
import io.micrometer.observation.ObservationRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.messages.*;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.content.MediaContent;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.session.*;
import org.springframework.ai.session.advisor.SessionAdvisors;
import org.springframework.ai.session.advisor.SessionMemoryAdvisor;
import org.springframework.ai.session.advisor.SessionTurnAdvisor;
import org.springframework.ai.session.compaction.*;
import org.springframework.ai.session.tool.SessionRecallTools;
import org.springframework.ai.tokenizer.TokenCountEstimator;
import reactor.core.scheduler.Schedulers;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

public class SessionAdvisorTest {

    // ==================== 基础行为 ====================

    @Nested
    @DisplayName("基础行为")
    class BasicBehavior {

        /**
         * 同时使用 SessionTurnAdvisor 和 SessionMemoryAdvisor（通过 SessionAdvisors 一起装配）。
         * 第二轮请求发给模型的 messages 中应该包含第一轮的用户消息和助手回复。
         */
        @Test
        public void testSessionMemoryAndTurnAdvisor() {
            SessionService sessionService = newSessionService();
            ScriptedChatModel chatModel = ScriptedChatModel.of("你好，小明！", "你叫小明。");
            ChatClient chatClient = ChatClient.builder(chatModel)
                    .defaultAdvisors(SessionAdvisors.builder(sessionService).build())
                    .build();

            String sessionId = "session-memory-and-turn-test";
            String firstAnswer = chatClient.prompt("我叫小明")
                    .advisors(SessionAdvisors.session(sessionId))
                    .call()
                    .content();
            String secondAnswer = chatClient.prompt("我叫什么名字？")
                    .advisors(SessionAdvisors.session(sessionId))
                    .call()
                    .content();

            assertEquals("你好，小明！", firstAnswer);
            assertEquals("你叫小明。", secondAnswer);

            List<List<Message>> requests = chatModel.getRequests();
            assertEquals(2, requests.size(), "两轮对话应调用模型两次");

            assertEquals(List.of("USER:我叫小明"), describeConversation(requests.get(0)));
            assertEquals(
                    List.of("USER:我叫小明", "ASSISTANT:你好，小明！", "USER:我叫什么名字？"),
                    describeConversation(requests.get(1)),
                    "第二轮请求应带上第一轮的历史");
            assertEquals(
                    List.of("USER:我叫小明", "ASSISTANT:你好，小明！", "USER:我叫什么名字？", "ASSISTANT:你叫小明。"),
                    describeConversation(sessionService.getActiveMessages(sessionId)),
                    "会话中应保存完整的四轮消息");
        }

        /**
         * 只使用 SessionMemoryAdvisor：验证它独立完成历史读取和持久化的能力。
         */
        @Test
        public void testSessionMemoryAdvisorAlone() {
            SessionService sessionService = newSessionService();
            ScriptedChatModel chatModel = ScriptedChatModel.of("你好，小明！", "你叫小明。");
            ChatClient chatClient = ChatClient.builder(chatModel)
                    .defaultAdvisors(SessionMemoryAdvisor.builder(sessionService).build())
                    .build();

            String sessionId = "session-memory-only-test";
            chatClient.prompt("我叫小明")
                    .advisors(a -> a.param(SessionMemoryAdvisor.SESSION_ID_CONTEXT_KEY, sessionId))
                    .call()
                    .content();
            chatClient.prompt("我叫什么名字？")
                    .advisors(a -> a.param(SessionMemoryAdvisor.SESSION_ID_CONTEXT_KEY, sessionId))
                    .call()
                    .content();

            List<List<Message>> requests = chatModel.getRequests();
            assertEquals(2, requests.size());
            assertEquals(
                    List.of("USER:我叫小明", "ASSISTANT:你好，小明！", "USER:我叫什么名字？"),
                    describeConversation(requests.get(1)),
                    "SessionMemoryAdvisor 应把历史消息拼到第二轮请求中");
            assertEquals(4, sessionService.getActiveMessages(sessionId).size());
        }

        /**
         * 不使用 SessionMemoryAdvisor，只使用 SessionTurnAdvisor：
         * SessionTurnAdvisor 负责会话的创建和轮次边界处理，但自身不保存对话历史，
         * 所以第二轮发给模型的消息里只有当前这一句用户消息，会话中也没有消息记录。
         */
        @Test
        public void testSessionTurnAdvisorWithoutSessionMemoryAdvisor() {
            SessionService sessionService = newSessionService();
            ScriptedChatModel chatModel = ScriptedChatModel.of("你好，小明！", "你叫小明。");
            ChatClient chatClient = ChatClient.builder(chatModel)
                    .defaultAdvisors(SessionTurnAdvisor.builder(sessionService).build())
                    .build();

            String sessionId = "session-turn-only-test";
            String firstAnswer = chatClient.prompt("我叫小明")
                    .advisors(SessionAdvisors.session(sessionId))
                    .call()
                    .content();
            String secondAnswer = chatClient.prompt("我叫什么名字？")
                    .advisors(SessionAdvisors.session(sessionId))
                    .call()
                    .content();

            assertEquals("你好，小明！", firstAnswer);
            assertEquals("你叫小明。", secondAnswer);
            assertNotNull(sessionService.findById(sessionId), "SessionTurnAdvisor 会在首次使用时创建会话");
            assertTrue(sessionService.getActiveMessages(sessionId).isEmpty(),
                    "没有 SessionMemoryAdvisor 时，对话消息不会被保存到会话中");

            List<List<Message>> requests = chatModel.getRequests();
            assertEquals(2, requests.size());
            assertEquals(List.of("USER:我叫小明"), describeConversation(requests.get(0)));
            assertEquals(
                    List.of("USER:我叫什么名字？"),
                    describeConversation(requests.get(1)),
                    "没有 SessionMemoryAdvisor 时，第二轮请求不会携带第一轮历史");
        }

        /**
         * 两个 ChatClient 共享同一个 SessionService 和 sessionId：
         * 会话状态在 SessionService 中，而不是绑定在某个 ChatClient 实例上。
         */
        @Test
        public void testTwoChatClientsShareSession() {
            SessionService sessionService = newSessionService();
            ScriptedChatModel firstModel = ScriptedChatModel.of("你好，小明！");
            ScriptedChatModel secondModel = ScriptedChatModel.of("你叫小明。");
            ChatClient firstClient = ChatClient.builder(firstModel)
                    .defaultAdvisors(SessionAdvisors.builder(sessionService).build())
                    .build();
            ChatClient secondClient = ChatClient.builder(secondModel)
                    .defaultAdvisors(SessionAdvisors.builder(sessionService).build())
                    .build();

            String sessionId = "shared-session-test";
            String firstAnswer = firstClient.prompt("我叫小明")
                    .advisors(SessionAdvisors.session(sessionId))
                    .call()
                    .content();
            String secondAnswer = secondClient.prompt("我叫什么名字？")
                    .advisors(SessionAdvisors.session(sessionId))
                    .call()
                    .content();

            assertEquals("你好，小明！", firstAnswer);
            assertEquals("你叫小明。", secondAnswer);
            assertEquals(
                    List.of("USER:我叫小明", "ASSISTANT:你好，小明！", "USER:我叫什么名字？"),
                    describeConversation(secondModel.getRequests().get(0)),
                    "第二个 ChatClient 应读到第一个 ChatClient 写入会话的历史");
            assertEquals(4, sessionService.getActiveMessages(sessionId).size());
        }

    }

    // ==================== 会话元数据、系统提示与事件关联 ====================

    @Nested
    @DisplayName("会话元数据、系统提示与事件关联")
    class MetadataAndEventBehavior {

        /**
         * 首次创建会话时，把 SESSION_METADATA_CONTEXT_KEY 里的元数据写入 Session；
         * 会话已经存在后，再次传入的元数据会被忽略，不会覆盖已有值。
         */
        @Test
        public void testSessionMetadataStoredOnCreation() {
            SessionService sessionService = newSessionService();
            ScriptedChatModel chatModel = ScriptedChatModel.of("你好", "再见");
            ChatClient chatClient = ChatClient.builder(chatModel)
                    .defaultAdvisors(SessionAdvisors.builder(sessionService).build())
                    .build();

            String sessionId = "session-metadata-test";
            Map<String, Object> metadata = Map.of(
                    SessionAttributes.AGENT_NAME, "support",
                    SessionAttributes.AGENT_VERSION, "1.0");

            chatClient.prompt("你好")
                    .advisors(SessionAdvisors.session(sessionId))
                    .advisors(a -> a.param(SessionMemoryAdvisor.SESSION_METADATA_CONTEXT_KEY, metadata))
                    .call()
                    .content();

            Session session = sessionService.findById(sessionId);
            assertNotNull(session);
            assertEquals("support", SessionAttributes.agentName(session));
            assertEquals("1.0", SessionAttributes.agentVersion(session));

            chatClient.prompt("再见")
                    .advisors(SessionAdvisors.session(sessionId))
                    .advisors(a -> a.param(SessionMemoryAdvisor.SESSION_METADATA_CONTEXT_KEY,
                            Map.of(SessionAttributes.AGENT_NAME, "other")))
                    .call()
                    .content();

            Session reloaded = sessionService.findById(sessionId);
            assertNotNull(reloaded);
            assertEquals("support", SessionAttributes.agentName(reloaded), "已存在的会话不会被后来的元数据覆盖");
        }

        /**
         * 只有开启了 allowSystemMessages 的 SessionService 才允许存储 SystemMessage；
         * 读取历史时只使用最新存储的系统提示，并且与请求里同文的系统提示只发送一次。
         */
        @Test
        public void testStoredSystemPromptsOnlyLatestIsSentAndDuplicateIsDeduped() {
            SessionService sessionService = newSessionService(true);
            String sessionId = "system-prompt-test";
            sessionService.findOrCreate(CreateSessionRequest.builder().id(sessionId).build());
            sessionService.appendMessage(sessionId, new SystemMessage("旧系统提示"));
            sessionService.appendMessage(sessionId, new SystemMessage("最新系统提示"));

            ScriptedChatModel chatModel = ScriptedChatModel.of("收到");
            ChatClient chatClient = ChatClient.builder(chatModel)
                    .defaultAdvisors(SessionAdvisors.builder(sessionService).build())
                    .build();

            String answer = chatClient.prompt()
                    .system("最新系统提示")
                    .system("请求里的额外提示")
                    .user("你好")
                    .advisors(SessionAdvisors.session(sessionId))
                    .call()
                    .content();

            assertEquals("收到", answer);
            assertEquals(
                    List.of(
                            "SYSTEM:最新系统提示",
                            "SYSTEM:请求里的额外提示",
                            "USER:你好"),
                    describe(chatModel.getRequests().get(0)),
                    "只发送最新系统提示；与请求同文的系统提示只发一次；旧系统提示被忽略");
        }

        /**
         * SessionMemoryAdvisor 会把本次请求事件 id 和响应事件 id 放进上下文，
         * 调用方可以用它们在会话日志里定位刚刚保存的消息。
         */
        @Test
        public void testEventIdsSetOnRequestAndResponseContext() {
            SessionService sessionService = newSessionService();
            ScriptedChatModel chatModel = ScriptedChatModel.of("你好，小明！");
            ChatClient chatClient = ChatClient.builder(chatModel)
                    .defaultAdvisors(SessionAdvisors.builder(sessionService).build())
                    .build();

            String sessionId = "event-id-test";
            ChatClientResponse response = chatClient.prompt("我叫小明")
                    .advisors(SessionAdvisors.session(sessionId))
                    .call()
                    .chatClientResponse();

            String requestEventId = (String) response.context()
                    .get(SessionMemoryAdvisor.REQUEST_EVENT_ID_CONTEXT_KEY);
            @SuppressWarnings("unchecked")
            List<String> responseEventIds = (List<String>) response.context()
                    .get(SessionMemoryAdvisor.RESPONSE_EVENT_IDS_CONTEXT_KEY);

            assertNotNull(requestEventId);
            assertNotNull(responseEventIds);
            assertEquals(1, responseEventIds.size());

            List<SessionEvent> events = sessionService.getEvents(sessionId);
            assertEquals(2, events.size());
            assertEquals(requestEventId, events.get(0).getId());
            assertEquals(MessageType.USER, events.get(0).getMessageType());
            assertEquals("我叫小明", events.get(0).getMessage().getText());
            assertEquals(responseEventIds.get(0), events.get(1).getId());
            assertEquals("你好，小明！", events.get(1).getMessage().getText());
        }

    }

    // ==================== 事件过滤器与消息过滤器 ====================

    @Nested
    @DisplayName("事件过滤器与消息过滤器")
    class FilterBehavior {

        /**
         * eventFilter(lastN(2)) 只读取最近的事件窗口（按轮次对齐，不拆开一轮），
         * 但会话里仍会保存完整的历史。
         */
        @Test
        public void testEventFilterLastNKeepsRecentTurnInPrompt() {
            SessionService sessionService = newSessionService();
            ScriptedChatModel chatModel = ScriptedChatModel.of("回复1", "回复2", "回复3", "回复4");
            ChatClient chatClient = ChatClient.builder(chatModel)
                    .defaultAdvisors(SessionAdvisors.builder(sessionService)
                            .memory(memory -> memory.eventFilter(EventFilter.lastN(2)))
                            .build())
                    .build();

            String sessionId = "filter-last-n-test";
            for (int i = 1; i <= 4; i++) {
                chatClient.prompt("问题" + i)
                        .advisors(SessionAdvisors.session(sessionId))
                        .call()
                        .content();
            }

            assertEquals(
                    List.of("USER:问题3", "ASSISTANT:回复3", "USER:问题4"),
                    describeConversation(chatModel.getRequests().get(3)),
                    "lastN(2) 只把最近一轮历史放进了第 4 轮请求");
            assertEquals(8, sessionService.getActiveMessages(sessionId).size(), "写入会话的完整历史不受读取过滤器影响");
        }

        /**
         * eventFilter 只保留 USER 类型的消息时，历史里只剩之前的用户消息，没有助手回复。
         */
        @Test
        public void testEventFilterMessageTypesOnlyUserHistory() {
            SessionService sessionService = newSessionService();
            ScriptedChatModel chatModel = ScriptedChatModel.of("回复1", "回复2");
            ChatClient chatClient = ChatClient.builder(chatModel)
                    .defaultAdvisors(SessionAdvisors.builder(sessionService)
                            .memory(memory -> memory.eventFilter(EventFilter.builder()
                                    .activeView(true)
                                    .messageTypes(Set.of(MessageType.USER))
                                    .build()))
                            .build())
                    .build();

            String sessionId = "filter-message-types-test";
            chatClient.prompt("问题1").advisors(SessionAdvisors.session(sessionId)).call().content();
            chatClient.prompt("问题2").advisors(SessionAdvisors.session(sessionId)).call().content();

            assertEquals(
                    List.of("USER:问题1", "USER:问题2"),
                    describeConversation(chatModel.getRequests().get(1)),
                    "messageTypes(USER) 只读取用户消息作为历史");
            assertEquals(4, sessionService.getActiveMessages(sessionId).size());
        }

        /**
         * 每次请求可以用 EVENT_FILTER_CONTEXT_KEY 传入一个 EventFilter，合并覆盖 advisor 的默认配置。
         */
        @Test
        public void testPerRequestEventFilterOverridesAdvisorDefault() {
            SessionService sessionService = newSessionService();
            ScriptedChatModel chatModel = ScriptedChatModel.of("回复1", "回复2", "回复3", "回复4");
            ChatClient chatClient = ChatClient.builder(chatModel)
                    .defaultAdvisors(SessionAdvisors.builder(sessionService).build())
                    .build();

            String sessionId = "filter-per-request-test";
            for (int i = 1; i <= 3; i++) {
                chatClient.prompt("问题" + i)
                        .advisors(SessionAdvisors.session(sessionId))
                        .call()
                        .content();
            }
            chatClient.prompt("问题4")
                    .advisors(SessionAdvisors.session(sessionId))
                    .advisors(a -> a.param(SessionMemoryAdvisor.EVENT_FILTER_CONTEXT_KEY, EventFilter.lastN(2)))
                    .call()
                    .content();

            assertEquals(
                    List.of("USER:问题3", "ASSISTANT:回复3", "USER:问题4"),
                    describeConversation(chatModel.getRequests().get(3)),
                    "请求级 EventFilter 应覆盖 advisor 默认的读取配置");
        }

        /**
         * 默认的 MessageFilter 会跳过空的助手消息（无文本、无工具调用、无媒体），
         * 避免把模型返回的空帧写入会话历史。
         */
        @Test
        public void testDefaultMessageFilterSkipsEmptyAssistantMessage() {
            SessionService sessionService = newSessionService();
            ScriptedChatModel chatModel = new ScriptedChatModel()
                    .thenEmptyAssistantMessage()
                    .thenReply("回复2");
            ChatClient chatClient = ChatClient.builder(chatModel)
                    .defaultAdvisors(SessionAdvisors.builder(sessionService).build())
                    .build();

            String sessionId = "filter-empty-message-test";
            chatClient.prompt("你好")
                    .advisors(SessionAdvisors.session(sessionId))
                    .call()
                    .content();
            assertEquals(
                    List.of("USER:你好"),
                    describeConversation(sessionService.getActiveMessages(sessionId)),
                    "空的助手消息不会被保存");

            chatClient.prompt("再问一次")
                    .advisors(SessionAdvisors.session(sessionId))
                    .call()
                    .content();
            assertEquals(
                    List.of("USER:你好", "USER:再问一次"),
                    describeConversation(chatModel.getRequests().get(1)),
                    "被跳过的空助手消息不会出现在下一轮 prompt 里");
        }

        /**
         * 自定义 MessageFilter：只保存包含关键字的用户/助手消息，被拒绝的消息不再持久化，
         * 但不影响本次请求实际发给模型的 prompt。
         */
        @Test
        public void testCustomMessageFilterRejectsUnmatchedMessages() {
            SessionService sessionService = newSessionService();
            ScriptedChatModel chatModel = ScriptedChatModel.of("好的，已记住", "聊点什么");
            ChatClient chatClient = ChatClient.builder(chatModel)
                    .defaultAdvisors(SessionAdvisors.builder(sessionService)
                            .memory(memory -> memory.messageFilter(
                                    MessageFilter.containsText("记").and(MessageFilter.skipEmptyMessages())))
                            .build())
                    .build();

            String sessionId = "filter-custom-message-test";
            chatClient.prompt("记住我喜欢咖啡")
                    .advisors(SessionAdvisors.session(sessionId))
                    .call()
                    .content();
            chatClient.prompt("随便聊聊")
                    .advisors(SessionAdvisors.session(sessionId))
                    .call()
                    .content();

            assertEquals(
                    List.of("USER:记住我喜欢咖啡", "ASSISTANT:好的，已记住", "USER:随便聊聊"),
                    describeConversation(chatModel.getRequests().get(1)),
                    "被拒绝的消息只影响持久化，不影响本轮发给模型的 prompt");
            assertEquals(
                    List.of("USER:记住我喜欢咖啡", "ASSISTANT:好的，已记住"),
                    describeConversation(sessionService.getActiveMessages(sessionId)),
                    "不包含关键字的消息不会被保存");
        }

        /**
         * 即使 MessageFilter 拒绝所有普通消息，工具调用与工具结果仍会被强制持久化，
         * 因为只保存一半会让重建出来的 prompt 不合法。
         */
        @Test
        public void testToolMessagesArePersistedWhenMessageFilterRejectsEverything() {
            SessionService sessionService = newSessionService();
            ScriptedChatModel chatModel = new ScriptedChatModel()
                    .thenToolCall("call-tool-filter-1", "getWeather", "{\"city\":\"Beijing\"}")
                    .thenReply("北京今天晴，25°C");
            ChatClient chatClient = ChatClient.builder(chatModel)
                    .defaultAdvisors(SessionAdvisors.builder(sessionService)
                            .memory(memory -> memory.messageFilter(MessageFilter.all().negate()))
                            .build())
                    .defaultTools(new WeatherTools())
                    .build();

            String sessionId = "filter-tool-message-test";
            String answer = chatClient.prompt("北京天气怎么样？")
                    .advisors(SessionAdvisors.session(sessionId))
                    .call()
                    .content();

            assertEquals("北京今天晴，25°C", answer);
            List<Message> stored = sessionService.getActiveMessages(sessionId);
            assertEquals(
                    List.of(MessageType.ASSISTANT, MessageType.TOOL),
                    stored.stream().map(Message::getMessageType).toList(),
                    "普通消息被过滤掉，但工具调用与工具结果始终持久化");
            assertTrue(stored.get(0) instanceof AssistantMessage assistant && assistant.hasToolCalls());
            assertEquals("\"Beijing 今天晴，25°C\"",
                    ((ToolResponseMessage) stored.get(1)).getResponses().get(0).responseData(),
                    "DefaultToolCallResultConverter 会把 String 返回值序列化成带引号的 JSON 字符串");
        }

    }

    // ==================== 工具调用循环 ====================

    @Nested
    @DisplayName("工具调用循环")
    class ToolLoopBehavior {

        /**
         * SessionMemoryAdvisor 位于工具调用循环内部，每一轮模型调用前后都会重建 prompt 并持久化；
         * 工具调用和工具结果进入会话历史，下一轮普通对话也能看到完整的工具历史。
         */
        @Test
        public void testToolLoopRoundByRoundAndPersistence() {
            SessionService sessionService = newSessionService();
            ScriptedChatModel chatModel = new ScriptedChatModel()
                    .thenToolCall("call-weather-1", "getWeather", "{\"city\":\"Beijing\"}")
                    .thenReply("北京今天晴，25°C")
                    .thenReply("上海今天多云，22°C");
            ChatClient chatClient = ChatClient.builder(chatModel)
                    .defaultAdvisors(SessionAdvisors.builder(sessionService).build())
                    .defaultTools(new WeatherTools())
                    .build();

            String sessionId = "tool-loop-session-test";
            String firstAnswer = chatClient.prompt("北京今天天气怎么样？")
                    .advisors(SessionAdvisors.session(sessionId))
                    .call()
                    .content();
            String secondAnswer = chatClient.prompt("那上海呢？")
                    .advisors(SessionAdvisors.session(sessionId))
                    .call()
                    .content();

            assertEquals("北京今天晴，25°C", firstAnswer);
            assertEquals("上海今天多云，22°C", secondAnswer);

            List<List<Message>> requests = chatModel.getRequests();
            assertEquals(3, requests.size(), "第 1 轮包含两次模型调用（工具调用 -> 最终回答），第 2 轮一次");
            assertEquals(List.of("USER:北京今天天气怎么样？"), describeConversation(requests.get(0)));
            assertEquals(
                    List.of(
                            "USER:北京今天天气怎么样？",
                            "ASSISTANT:[toolCalls: getWeather(call-weather-1)]",
                            "TOOL:[responses: getWeather(call-weather-1)->\"Beijing 今天晴，25°C\"]"),
                    describeConversation(requests.get(1)),
                    "工具循环第 2 次请求应带上当前轮的用户消息、工具调用与工具结果");
            assertEquals(
                    List.of(
                            "USER:北京今天天气怎么样？",
                            "ASSISTANT:[toolCalls: getWeather(call-weather-1)]",
                            "TOOL:[responses: getWeather(call-weather-1)->\"Beijing 今天晴，25°C\"]",
                            "ASSISTANT:北京今天晴，25°C",
                            "USER:那上海呢？"),
                    describeConversation(requests.get(2)),
                    "下一轮普通对话的请求应包含上一轮完整的工具调用历史");
            assertEquals(
                    List.of(
                            "USER:北京今天天气怎么样？",
                            "ASSISTANT:[toolCalls: getWeather(call-weather-1)]",
                            "TOOL:[responses: getWeather(call-weather-1)->\"Beijing 今天晴，25°C\"]",
                            "ASSISTANT:北京今天晴，25°C",
                            "USER:那上海呢？",
                            "ASSISTANT:上海今天多云，22°C"),
                    describeConversation(sessionService.getActiveMessages(sessionId)));
        }

        /**
         * 上一轮以没有结果的工具调用结尾（例如等待确认后中断），新一轮对话开始前
         * SessionTurnAdvisor 会给它补上 UNANSWERED_TOOL_RESULT，让日志和 prompt 都合法。
         */
        @Test
        public void testUnansweredToolCallGetsSyntheticResultOnNextTurn() {
            SessionService sessionService = newSessionService();
            ScriptedChatModel chatModel = ScriptedChatModel.of("你好！", "这是新的一轮");
            ChatClient chatClient = ChatClient.builder(chatModel)
                    .defaultAdvisors(SessionAdvisors.builder(sessionService).build())
                    .build();

            String sessionId = "unanswered-tool-call-test";
            chatClient.prompt("你好").advisors(SessionAdvisors.session(sessionId)).call().content();

            AssistantMessage unansweredToolCall = AssistantMessage.builder()
                    .content("")
                    .toolCalls(List.of(new AssistantMessage.ToolCall(
                            "call-abandoned", "function", "getWeather", "{\"city\":\"Beijing\"}")))
                    .build();
            sessionService.appendMessage(sessionId, unansweredToolCall);

            String answer = chatClient.prompt("继续")
                    .advisors(SessionAdvisors.session(sessionId))
                    .call()
                    .content();

            assertEquals("这是新的一轮", answer);
            ToolResponseMessage toolResponse = sessionService.getActiveMessages(sessionId).stream()
                    .filter(ToolResponseMessage.class::isInstance)
                    .map(ToolResponseMessage.class::cast)
                    .findFirst()
                    .orElseThrow();
            assertEquals(1, toolResponse.getResponses().size());
            assertEquals("call-abandoned", toolResponse.getResponses().get(0).id());
            assertEquals(SessionTurnAdvisor.UNANSWERED_TOOL_RESULT,
                    toolResponse.getResponses().get(0).responseData());
            assertEquals(
                    List.of(
                            "USER:你好",
                            "ASSISTANT:你好！",
                            "ASSISTANT:[toolCalls: getWeather(call-abandoned)]",
                            "TOOL:[responses: getWeather(call-abandoned)->" + SessionTurnAdvisor.UNANSWERED_TOOL_RESULT + "]",
                            "USER:继续"),
                    describeConversation(chatModel.getRequests().get(1)));
        }

        /**
         * returnDirect 工具会让工具循环提前结束、不再调用模型；
         * SessionTurnAdvisor 负责把这次工具结果补存到会话中，保证历史完整。
         */
        @Test
        public void testReturnDirectToolResultStoredByTurnAdvisor() {
            SessionService sessionService = newSessionService();
            ScriptedChatModel chatModel = new ScriptedChatModel()
                    .thenToolCall("call-direct-1", "echoDirect", "{\"text\":\"hello\"}");
            ChatClient chatClient = ChatClient.builder(chatModel)
                    .defaultAdvisors(SessionAdvisors.builder(sessionService).build())
                    .defaultTools(new DirectTools())
                    .build();

            String sessionId = "return-direct-test";
            String answer = chatClient.prompt("直接返回 hello")
                    .advisors(SessionAdvisors.session(sessionId))
                    .call()
                    .content();

            assertEquals("\"直接返回：hello\"", answer);
            assertEquals(1, chatModel.getRequests().size(), "returnDirect 工具不会再把结果发回模型");
            assertEquals(
                    List.of(
                            "USER:直接返回 hello",
                            "ASSISTANT:[toolCalls: echoDirect(call-direct-1)]",
                            "TOOL:[responses: echoDirect(call-direct-1)->\"直接返回：hello\"]"),
                    describeConversation(sessionService.getActiveMessages(sessionId)),
                    "returnDirect 提前结束循环时由 SessionTurnAdvisor 补存工具结果");
        }

        /**
         * 工具调用次数超过上限时，工具循环以 ToolCallLimitExceededException 的 finishReason 结束，
         * SessionTurnAdvisor 会把超限说明补存为工具结果。
         */
        @Test
        public void testToolCallLimitBreachStoresResults() {
            SessionService sessionService = newSessionService();
            ScriptedChatModel chatModel = new ScriptedChatModel()
                    .thenToolCall("call-limit-1", "getWeather", "{\"city\":\"Beijing\"}")
                    .thenToolCall("call-limit-2", "getWeather", "{\"city\":\"Shanghai\"}");
            DefaultToolCallingManager toolCallingManager = DefaultToolCallingManager.builder()
                    .maxCallsPerTool(1)
                    .build();
            ChatClient chatClient = ChatClient.builder(chatModel, ObservationRegistry.NOOP, null, null,
                            ToolCallingAdvisor.builder().toolCallingManager(toolCallingManager))
                    .defaultAdvisors(SessionAdvisors.builder(sessionService).build())
                    .defaultTools(new WeatherTools())
                    .build();

            String sessionId = "tool-call-limit-test";
            String answer = chatClient.prompt("查一下北京和上海的天气")
                    .advisors(SessionAdvisors.session(sessionId))
                    .call()
                    .content();

            assertEquals(
                    "Tool call limit (1) exceeded for tool 'getWeather'. No further calls to this tool are allowed in this turn.",
                    answer);
            assertEquals(2, chatModel.getRequests().size(), "超过工具调用上限后不再继续调用模型");
            assertEquals(
                    List.of(
                            "USER:查一下北京和上海的天气",
                            "ASSISTANT:[toolCalls: getWeather(call-limit-1)]",
                            "TOOL:[responses: getWeather(call-limit-1)->\"Beijing 今天晴，25°C\"]",
                            "ASSISTANT:[toolCalls: getWeather(call-limit-2)]",
                            "TOOL:[responses: getWeather(call-limit-2)->Tool call limit (1) exceeded for tool 'getWeather'. No further calls to this tool are allowed in this turn.]"),
                    describeConversation(sessionService.getActiveMessages(sessionId)),
                    "超限中止时 SessionTurnAdvisor 负责把超限结果补存到会话");
        }

        /**
         * sessionIdInToolContext(true) 会把 sessionId 放进本次调用的 toolContext，
         * 这样 SessionRecallTools 不用调用方再次传参就能搜索当前会话的历史。
         */
        @Test
        public void testSessionIdInToolContextLetsRecallToolsSearchTheSession() {
            SessionService sessionService = newSessionService();
            ScriptedChatModel chatModel = new ScriptedChatModel()
                    .thenReply("咖啡很好喝")
                    .thenToolCall("call-recall-1", "conversation_search", "{\"query\":\"咖啡\"}")
                    .thenReply("你说过你喜欢喝咖啡");
            ChatClient chatClient = ChatClient.builder(chatModel)
                    .defaultAdvisors(SessionAdvisors.builder(sessionService)
                            .sessionIdInToolContext(true)
                            .build())
                    .defaultTools(SessionRecallTools.builder(sessionService).build())
                    .build();

            String sessionId = "recall-tools-test";
            chatClient.prompt("我喜欢喝咖啡")
                    .advisors(SessionAdvisors.session(sessionId))
                    .call()
                    .content();
            String answer = chatClient.prompt("我之前说过什么？")
                    .advisors(SessionAdvisors.session(sessionId))
                    .call()
                    .content();

            assertEquals("你说过你喜欢喝咖啡", answer);
            assertEquals(3, chatModel.getRequests().size());
            String toolResult = describeConversation(chatModel.getRequests().get(2)).stream()
                    .filter(line -> line.startsWith("TOOL:"))
                    .findFirst()
                    .orElseThrow();
            assertTrue(toolResult.contains("我喜欢喝咖啡"), "conversation_search 应能搜到之前保存的用户消息");

            ChatOptions options = chatModel.getRequestOptions().get(1);
            assertInstanceOf(ToolCallingChatOptions.class, options);
            assertEquals(sessionId,
                    ((ToolCallingChatOptions) options).getToolContext()
                            .get(SessionMemoryAdvisor.SESSION_ID_CONTEXT_KEY),
                    "sessionIdInToolContext(true) 应把 sessionId 放进每次模型调用的 toolContext");
        }

        /**
         * 默认 sessionIdInToolContext(false)：调用方没有通过 toolContext 传 sessionId 时，
         * conversation_search 会返回缺少 sessionId 的错误提示，而不是搜索到其他会话。
         */
        @Test
        public void testRecallToolsWithoutSessionIdInToolContextReturnsError() {
            SessionService sessionService = newSessionService();
            ScriptedChatModel chatModel = new ScriptedChatModel()
                    .thenToolCall("call-recall-2", "conversation_search", "{\"query\":\"咖啡\"}")
                    .thenReply("我不知道");
            ChatClient chatClient = ChatClient.builder(chatModel)
                    .defaultAdvisors(SessionAdvisors.builder(sessionService).build())
                    .defaultTools(SessionRecallTools.builder(sessionService).build())
                    .build();

            String sessionId = "recall-tools-without-session-id-test";
            String answer = chatClient.prompt("我之前说过什么？")
                    .advisors(SessionAdvisors.session(sessionId))
                    .toolContext(Map.of("other", "value"))
                    .call()
                    .content();

            assertEquals("我不知道", answer);
            String toolResult = describeConversation(chatModel.getRequests().get(1)).stream()
                    .filter(line -> line.startsWith("TOOL:"))
                    .findFirst()
                    .orElseThrow();
            assertTrue(toolResult.contains("no session id was provided"),
                    "没有在 toolContext 里提供 sessionId 时，conversation_search 应返回错误提示");
        }

    }

    // ==================== 会话压缩（Compaction） ====================

    @Nested
    @DisplayName("会话压缩（Compaction）")
    class CompactionBehavior {

        /**
         * TurnCountTrigger(2) + lastTurns(1) + 摘要器：
         * 第 3 轮结束后触发压缩，把前两轮（被覆盖事件）交给摘要器，
         * active 视图变成“摘要 + 最近一轮”，完整日志仍保留全部原始消息。
         */
        @Test
        public void testTurnCountCompactionWithSummarizer() {
            SessionService sessionService = newSessionService();
            AtomicReference<SummaryRequest> capturedRequest = new AtomicReference<>();
            CompactionSummarizer summarizer = request -> {
                capturedRequest.set(request);
                return List.of(
                        new UserMessage("[历史摘要] 用户叫小明，住在北京"),
                        new AssistantMessage("好的，已了解历史摘要"));
            };
            ScriptedChatModel chatModel = ScriptedChatModel.of("你好，小明！", "北京不错", "猫很可爱", "你喜欢猫");
            ChatClient chatClient = ChatClient.builder(chatModel)
                    .defaultAdvisors(SessionAdvisors.builder(sessionService)
                            .compaction(new TurnCountTrigger(2), WindowCompactionStrategy.builder()
                                    .lastTurns(1)
                                    .summarizer(summarizer)
                                    .build())
                            .build())
                    .build();

            String sessionId = "compaction-summary-test";
            chatClient.prompt("我叫小明").advisors(SessionAdvisors.session(sessionId)).call().content();
            chatClient.prompt("我住在北京").advisors(SessionAdvisors.session(sessionId)).call().content();
            chatClient.prompt("我喜欢猫").advisors(SessionAdvisors.session(sessionId)).call().content();

            SummaryRequest summaryRequest = capturedRequest.get();
            assertNotNull(summaryRequest, "第 3 轮结束后应触发压缩");
            assertEquals(
                    List.of("我叫小明", "你好，小明！", "我住在北京", "北京不错"),
                    summaryRequest.covered().stream().map(event -> event.getMessage().getText()).toList(),
                    "摘要器应收到被覆盖的前两轮消息");
            assertEquals(
                    List.of("我喜欢猫", "猫很可爱"),
                    summaryRequest.preserved().stream().map(event -> event.getMessage().getText()).toList(),
                    "最近一轮应被保留");

            assertEquals(
                    List.of(
                            "USER:[历史摘要] 用户叫小明，住在北京",
                            "ASSISTANT:好的，已了解历史摘要",
                            "USER:我喜欢猫",
                            "ASSISTANT:猫很可爱"),
                    describeConversation(sessionService.getActiveMessages(sessionId)),
                    "active 视图应变成摘要 + 最近一轮");
            assertEquals(8, sessionService.getMessages(sessionId).size(), "完整日志保留原始 6 条消息 + 2 条摘要消息");
            assertEquals(1, sessionService.getEvents(sessionId).stream()
                    .filter(event -> EventType.COMPACTION.equals(event.getType()))
                    .count(), "日志中应记录一个 COMPACTION 边界事件");
            assertEquals(1, sessionService.searchEvents(sessionId, EventQuery.keyword("住在北京")).size(),
                    "被压缩移出 active 视图的旧消息仍可通过搜索在完整日志中找到");

            chatClient.prompt("那我喜欢什么动物？")
                    .advisors(SessionAdvisors.session(sessionId))
                    .call()
                    .content();

            assertEquals(
                    List.of(
                            "USER:[历史摘要] 用户叫小明，住在北京",
                            "ASSISTANT:好的，已了解历史摘要",
                            "USER:我喜欢猫",
                            "ASSISTANT:猫很可爱",
                            "USER:那我喜欢什么动物？"),
                    describeConversation(chatModel.getRequests().get(3)),
                    "下一轮请求应带上摘要，而不是被覆盖的旧消息");
            assertEquals(6, sessionService.getActiveMessages(sessionId).size(),
                    "下一轮结束后 active 视图为摘要 + 两轮对话");
        }

        /**
         * 没有摘要器的普通窗口压缩：旧轮次直接从 active 视图移出，不写摘要事件。
         */
        @Test
        public void testTurnCountCompactionWithoutSummarizer() {
            SessionService sessionService = newSessionService();
            ScriptedChatModel chatModel = ScriptedChatModel.of("你好，小明！", "北京不错", "猫很可爱", "你喜欢猫");
            ChatClient chatClient = ChatClient.builder(chatModel)
                    .defaultAdvisors(SessionAdvisors.builder(sessionService)
                            .compaction(new TurnCountTrigger(2), WindowCompactionStrategy.builder()
                                    .lastTurns(1)
                                    .build())
                            .build())
                    .build();

            String sessionId = "compaction-plain-window-test";
            chatClient.prompt("我叫小明").advisors(SessionAdvisors.session(sessionId)).call().content();
            chatClient.prompt("我住在北京").advisors(SessionAdvisors.session(sessionId)).call().content();
            chatClient.prompt("我喜欢猫").advisors(SessionAdvisors.session(sessionId)).call().content();

            assertEquals(
                    List.of("USER:我喜欢猫", "ASSISTANT:猫很可爱"),
                    describeConversation(sessionService.getActiveMessages(sessionId)),
                    "没有摘要器时旧轮次直接移出 active 视图");
            assertEquals(6, sessionService.getMessages(sessionId).size(), "完整日志仍保留全部 6 条原始消息");
            assertEquals(7, sessionService.getEvents(sessionId).size(), "完整日志 = 6 条消息 + 1 条 COMPACTION 边界事件");

            chatClient.prompt("那我喜欢什么动物？")
                    .advisors(SessionAdvisors.session(sessionId))
                    .call()
                    .content();

            assertEquals(
                    List.of(
                            "USER:我喜欢猫",
                            "ASSISTANT:猫很可爱",
                            "USER:那我喜欢什么动物？"),
                    describeConversation(chatModel.getRequests().get(3)),
                    "下一轮请求只带保留的最新一轮历史");
        }

        /**
         * TokenCountTrigger + tokenBudget 窗口：阈值和预算都用同一个确定性 TokenCountEstimator（每个事件 1 个 token）。
         */
        @Test
        public void testTokenCountCompactionKeepsTokenBudgetWindow() {
            SessionService sessionService = newSessionService();
            TokenCountEstimator oneTokenPerEvent = new TokenCountEstimator() {
                @Override
                public int estimate(String text) {
                    return 1;
                }

                @Override
                public int estimate(MediaContent mediaContent) {
                    return 1;
                }

                @Override
                public int estimate(Iterable<MediaContent> mediaContents) {
                    return 1;
                }
            };
            ScriptedChatModel chatModel = ScriptedChatModel.of("回复1", "回复2", "回复3");
            ChatClient chatClient = ChatClient.builder(chatModel)
                    .defaultAdvisors(SessionAdvisors.builder(sessionService)
                            .compaction(
                                    TokenCountTrigger.builder()
                                            .threshold(3)
                                            .tokenCountEstimator(oneTokenPerEvent)
                                            .build(),
                                    WindowCompactionStrategy.builder()
                                            .tokenBudget(2)
                                            .tokenCountEstimator(oneTokenPerEvent)
                                            .build())
                            .build())
                    .build();

            String sessionId = "compaction-token-budget-test";
            chatClient.prompt("问题1").advisors(SessionAdvisors.session(sessionId)).call().content();
            assertEquals(2, sessionService.getActiveMessages(sessionId).size(), "第 1 轮 2 个事件未达到阈值 3，不压缩");

            chatClient.prompt("问题2").advisors(SessionAdvisors.session(sessionId)).call().content();
            assertEquals(
                    List.of("USER:问题2", "ASSISTANT:回复2"),
                    describeConversation(sessionService.getActiveMessages(sessionId)),
                    "第 2 轮后 4 个事件达到阈值，tokenBudget(2) 只保留最近 2 个事件");

            chatClient.prompt("问题3").advisors(SessionAdvisors.session(sessionId)).call().content();
            assertEquals(
                    List.of("USER:问题2", "ASSISTANT:回复2", "USER:问题3"),
                    describeConversation(chatModel.getRequests().get(2)),
                    "第 3 轮请求应带上 tokenBudget 窗口保留的上一轮历史");
            assertEquals(6, sessionService.getMessages(sessionId).size(), "完整日志仍保留全部 6 条消息");
        }

        /**
         * asyncCompaction(true)：压缩任务交给配置的 Scheduler 异步执行。
         * 测试里使用 Schedulers.immediate() 在调用线程内联执行，避免 sleep/轮询带来的不稳定。
         */
        @Test
        public void testAsyncCompactionRunsOnConfiguredScheduler() {
            SessionService sessionService = newSessionService();
            ScriptedChatModel chatModel = ScriptedChatModel.of("回复1", "回复2", "回复3");
            ChatClient chatClient = ChatClient.builder(chatModel)
                    .defaultAdvisors(SessionAdvisors.builder(sessionService)
                            .scheduler(Schedulers.immediate())
                            .asyncCompaction(true)
                            .compaction(new TurnCountTrigger(2), WindowCompactionStrategy.builder()
                                    .lastTurns(1)
                                    .build())
                            .build())
                    .build();

            String sessionId = "compaction-async-test";
            chatClient.prompt("问题1").advisors(SessionAdvisors.session(sessionId)).call().content();
            chatClient.prompt("问题2").advisors(SessionAdvisors.session(sessionId)).call().content();
            chatClient.prompt("问题3").advisors(SessionAdvisors.session(sessionId)).call().content();

            assertEquals(
                    List.of("USER:问题3", "ASSISTANT:回复3"),
                    describeConversation(sessionService.getActiveMessages(sessionId)),
                    "异步分支同样完成压缩，active 视图只保留最近一轮");
            assertEquals(7, sessionService.getEvents(sessionId).size(), "完整日志 = 6 条消息 + 1 条 COMPACTION 边界事件");
        }

        /**
         * 压缩写出的摘要事件是 synthetic 事件；请求级 EventFilter 设置 excludeSynthetic(true) 时，
         * 摘要不会再被拼进 prompt。
         */
        @Test
        public void testCompactionSummaryCanBeExcludedByEventFilter() {
            SessionService sessionService = newSessionService();
            CompactionSummarizer summarizer = request -> List.of(
                    new UserMessage("[历史摘要]"),
                    new AssistantMessage("好的"));
            ScriptedChatModel chatModel = ScriptedChatModel.of("回复1", "回复2", "回复3");
            ChatClient chatClient = ChatClient.builder(chatModel)
                    .defaultAdvisors(SessionAdvisors.builder(sessionService)
                            .compaction(new TurnCountTrigger(1), WindowCompactionStrategy.builder()
                                    .lastTurns(1)
                                    .summarizer(summarizer)
                                    .build())
                            .build())
                    .build();

            String sessionId = "compaction-exclude-synthetic-test";
            chatClient.prompt("问题1").advisors(SessionAdvisors.session(sessionId)).call().content();
            chatClient.prompt("问题2").advisors(SessionAdvisors.session(sessionId)).call().content();

            assertEquals(
                    List.of("USER:[历史摘要]", "ASSISTANT:好的", "USER:问题2", "ASSISTANT:回复2"),
                    describeConversation(sessionService.getActiveMessages(sessionId)),
                    "第 2 轮结束后触发压缩，active 视图包含摘要和最近一轮");

            chatClient.prompt("问题3")
                    .advisors(SessionAdvisors.session(sessionId))
                    .advisors(a -> a.param(SessionMemoryAdvisor.EVENT_FILTER_CONTEXT_KEY,
                            EventFilter.builder().excludeSynthetic(true).build()))
                    .call()
                    .content();

            assertEquals(
                    List.of("USER:问题2", "ASSISTANT:回复2", "USER:问题3"),
                    describeConversation(chatModel.getRequests().get(2)),
                    "excludeSynthetic(true) 过滤掉压缩写出的 synthetic 摘要事件");
        }

    }

    // ==================== 流式与错误路径 ====================

    @Nested
    @DisplayName("流式与错误路径")
    class StreamAndErrorBehavior {

        /**
         * 流式调用走 SessionMemoryAdvisor.adviseStream，同样会读取会话历史并持久化本轮对话。
         */
        @Test
        public void testStreamingCallKeepsSessionHistory() {
            SessionService sessionService = newSessionService();
            ScriptedChatModel chatModel = ScriptedChatModel.of("你好，小明！", "你叫小明。");
            ChatClient chatClient = ChatClient.builder(chatModel)
                    .defaultAdvisors(SessionAdvisors.builder(sessionService).build())
                    .build();

            String sessionId = "stream-session-test";
            String firstAnswer = String.join("", chatClient.prompt("我叫小明")
                    .advisors(SessionAdvisors.session(sessionId))
                    .stream()
                    .content()
                    .collectList()
                    .block());
            String secondAnswer = String.join("", chatClient.prompt("我叫什么名字？")
                    .advisors(SessionAdvisors.session(sessionId))
                    .stream()
                    .content()
                    .collectList()
                    .block());

            assertEquals("你好，小明！", firstAnswer);
            assertEquals("你叫小明。", secondAnswer);
            assertEquals(2, chatModel.getRequests().size());
            assertEquals(
                    List.of("USER:我叫小明", "ASSISTANT:你好，小明！", "USER:我叫什么名字？"),
                    describeConversation(chatModel.getRequests().get(1)),
                    "流式调用同样会读取并保存会话历史");
            assertEquals(4, sessionService.getActiveMessages(sessionId).size());
        }

        /**
         * 每次请求都必须带 sessionId，缺失时直接抛 IllegalStateException，避免会话被意外共享。
         */
        @Test
        public void testMissingSessionIdThrows() {
            SessionService sessionService = newSessionService();
            ChatClient chatClient = ChatClient.builder(ScriptedChatModel.of("你好"))
                    .defaultAdvisors(SessionAdvisors.builder(sessionService).build())
                    .build();

            IllegalStateException exception = assertThrows(IllegalStateException.class,
                    () -> chatClient.prompt("你好").call().content());
            assertTrue(exception.getMessage().contains("No session ID found in advisor context"));
        }

        /**
         * SESSION_METADATA_CONTEXT_KEY 的值不是 Map 时，抛出 IllegalArgumentException。
         */
        @Test
        public void testNonMapSessionMetadataThrows() {
            SessionService sessionService = newSessionService();
            ChatClient chatClient = ChatClient.builder(ScriptedChatModel.of("你好"))
                    .defaultAdvisors(SessionAdvisors.builder(sessionService).build())
                    .build();

            String sessionId = "invalid-metadata-test";
            IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                    () -> chatClient.prompt("你好")
                            .advisors(SessionAdvisors.session(sessionId))
                            .advisors(a -> a.param(SessionMemoryAdvisor.SESSION_METADATA_CONTEXT_KEY, "not-a-map"))
                            .call()
                            .content());
            assertTrue(exception.getMessage().contains("must be a Map"));
        }

        /**
         * EVENT_FILTER_CONTEXT_KEY 的值不是 EventFilter 时，抛出 IllegalArgumentException。
         */
        @Test
        public void testInvalidEventFilterContextValueThrows() {
            SessionService sessionService = newSessionService();
            ChatClient chatClient = ChatClient.builder(ScriptedChatModel.of("你好"))
                    .defaultAdvisors(SessionAdvisors.builder(sessionService).build())
                    .build();

            String sessionId = "invalid-event-filter-test";
            IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                    () -> chatClient.prompt("你好")
                            .advisors(SessionAdvisors.session(sessionId))
                            .advisors(a -> a.param(SessionMemoryAdvisor.EVENT_FILTER_CONTEXT_KEY,
                                    "not-an-event-filter"))
                            .call()
                            .content());
            assertTrue(exception.getMessage().contains("must be an EventFilter"));
        }

        /**
         * 默认 SessionService 不允许持久化 SystemMessage，直接写入会抛 IllegalArgumentException。
         */
        @Test
        public void testStoringSystemMessageIsRejectedByDefault() {
            SessionService sessionService = newSessionService();
            String sessionId = "system-message-rejected-test";
            sessionService.findOrCreate(CreateSessionRequest.builder().id(sessionId).build());

            IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                    () -> sessionService.appendMessage(sessionId, new SystemMessage("系统提示")));
            assertTrue(exception.getMessage().contains("Storing a SystemMessage"));
        }

    }

    // ==================== 工具方法 ====================

    private static SessionService newSessionService() {
        return newSessionService(false);
    }

    private static SessionService newSessionService(boolean allowSystemMessages) {
        return DefaultSessionService.builder()
                .sessionRepository(InMemorySessionRepository.builder().build())
                .allowSystemMessages(allowSystemMessages)
                .build();
    }

    private static List<String> describeConversation(List<Message> messages) {
        return messages.stream()
                .filter(message -> !(message instanceof SystemMessage))
                .map(SessionAdvisorTest::describeMessage)
                .toList();
    }

    private static List<String> describe(List<Message> messages) {
        return messages.stream()
                .map(SessionAdvisorTest::describeMessage)
                .toList();
    }

    private static String describeMessage(Message message) {
        if (message instanceof AssistantMessage assistant && assistant.hasToolCalls()) {
            String toolCalls = assistant.getToolCalls().stream()
                    .map(call -> call.name() + "(" + call.id() + ")")
                    .collect(Collectors.joining(","));
            return "ASSISTANT:" + Objects.toString(assistant.getText(), "") + "[toolCalls: " + toolCalls + "]";
        }
        if (message instanceof ToolResponseMessage toolResponse) {
            String responses = toolResponse.getResponses().stream()
                    .map(response -> response.name() + "(" + response.id() + ")->" + response.responseData())
                    .collect(Collectors.joining(","));
            return "TOOL:[responses: " + responses + "]";
        }
        return message.getMessageType().name() + ":" + message.getText();
    }

}
