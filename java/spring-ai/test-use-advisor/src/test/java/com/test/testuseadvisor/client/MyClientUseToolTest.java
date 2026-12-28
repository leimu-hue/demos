package com.test.testuseadvisor.client;

import com.test.testuseadvisor.TestUseAdvisorApplication;
import com.test.testuseadvisor.tool.TreeReadTool;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.*;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.ArrayList;
import java.util.List;

/**
 * 使用 ChatClient 代替 ChatModel 手动工具处理
 */
@SpringBootTest(classes = TestUseAdvisorApplication.class)
public class MyClientUseToolTest {

    @Autowired
    private ChatClient chatClient;

    @Autowired
    private ToolCallingManager toolCallingManager;

    @Autowired
    private TreeReadTool treeReadTool;

    @Test
    public void testApproveOperation() {
        // 保存结果
        List<Message> messages = new ArrayList<>();
        // 保存第一次消息
        messages.add(new UserMessage("帮我看一下 D:\\my_project 下有什么文件。并且帮我向 D:\\a.txt 文本中追加‘我是谁’"));
        // 编写提示词
        Prompt prompt = new Prompt(messages);

        ChatResponse chatResponse = chatClient.prompt(prompt)
                .call().chatResponse();
        if (ToolCallDecisions.isAwaitingDecision(chatResponse)) {
            List<ToolCallDecision> decisions = ToolCallDecisions.toolCallKeys(chatResponse.getResult().getOutput())
                    .stream().map(ToolCallDecision::allow).toList();

            prompt = prompt.mutate()
                    .chatOptions(ToolCallingChatOptions.builder()
                            .toolCallbacks(ToolCallbacks.from(treeReadTool))
                            .build())
                    .build();

            ToolExecutionResult toolExecutionResult = toolCallingManager.executeToolCalls(prompt, chatResponse, new ToolCallDecisions(decisions));
            if (toolExecutionResult.returnDirect()) {
                chatResponse = ChatResponse.builder()
                        .from(chatResponse).generations(ToolExecutionResult.buildGenerations(toolExecutionResult))
                        .build();
            } else {
                chatResponse = chatClient.prompt(new Prompt(toolExecutionResult.conversationHistory())).call().chatResponse();
            }
        }
        System.out.println("content = " + chatResponse.getResult().getOutput().getText());
    }


}
