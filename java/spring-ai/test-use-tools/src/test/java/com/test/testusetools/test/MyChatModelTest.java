package com.test.testusetools.test;

import com.test.testusetools.TestUseToolsApplication;
import com.test.testusetools.tools.TreeReadTool;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.*;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.ArrayList;
import java.util.List;

@SpringBootTest(classes = TestUseToolsApplication.class)
public class MyChatModelTest {

    @Autowired
    private ChatModel chatModel;

    @Autowired
    private ToolCallingManager toolCallingManager;

    @Test
    public void testWriteLoopToCallTool() {
        // 先定义一个工具
        ToolCallback[] toolCallbacks = ToolCallbacks.from(new TreeReadTool());
        // 定义参数
        OpenAiChatOptions options = OpenAiChatOptions.builder()
                .model("deepseek-flash")
                .toolCallbacks(toolCallbacks).build();
        // 保存结果
        List<Message> messages = new ArrayList<>();
        // 保存第一次消息
        messages.add(new UserMessage("帮我看一下 D:\\my_project 下有什么文件。并且帮我向 D:\\a.txt 文本中追加‘我是谁’"));
        // 编写提示词
        Prompt prompt = new Prompt(messages, options);
        // 调用一次大模型
        ChatResponse chatResponse = chatModel.call(prompt);

        // 判断是否存在工具调用
        while (chatResponse.hasToolCalls()) {
            // 获取此次回复
            AssistantMessage message = chatResponse.getResult().getOutput();
            messages.add(message);

            // 调用工具
            ToolExecutionResult toolExecutionResult;
            Prompt toolExecutePrompt = new Prompt(messages, options);
            try {
                toolExecutionResult = toolCallingManager.executeToolCalls(toolExecutePrompt, chatResponse);
            } catch (ToolCallConfirmationRequiredException e) {
                // 如果需要审批, 内部会抛异常进行相关审批操作
                System.out.println("进行工具审批调用");
                List<ToolCallDecision> decisions = ToolCallDecisions.toolCallKeys(message).stream()
                        .map(ToolCallDecision::allow).toList();
                toolExecutionResult = toolCallingManager.executeToolCalls(toolExecutePrompt, chatResponse, new ToolCallDecisions(decisions));
            }
            // 可能会存在多个工具，所以如果存在工具调用就直接替换消息
            messages = toolExecutionResult.conversationHistory();

            if (toolExecutionResult.returnDirect()) {
                // 如果直接返回结果，就通过 ToolExecutionResult.buildGenerations 来构造一个返回结果即可
                chatResponse = ChatResponse.builder()
                        .from(chatResponse)
                        .generations(ToolExecutionResult.buildGenerations(toolExecutionResult))
                        .build();
                break;
            }
            chatResponse = chatModel.call(new Prompt(messages, options));
        }
        System.out.println("已结束, 得到结果为: " + chatResponse.getResult().getOutput().getText());
    }

}
