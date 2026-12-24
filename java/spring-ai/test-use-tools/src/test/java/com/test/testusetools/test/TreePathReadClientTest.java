package com.test.testusetools.test;

import com.test.testusetools.TestUseToolsApplication;
import com.test.testusetools.tools.TreeReadTool;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.*;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

@SpringBootTest(classes = TestUseToolsApplication.class)
public class TreePathReadClientTest {

    @Autowired
    @Qualifier("treeReadChatClient")
    private ChatClient myChatClient;

    @Autowired
    private ToolCallingManager toolCallingManager;

    @Test
    public void testApproveOperation() {
        Prompt prompt = Prompt.builder()
                .content("帮我看一下 D:\\my_project 下有什么文件。并且帮我向 D:\\a.txt 文本中追加‘我是谁’")
                .build();
        ChatResponse chatResponse = myChatClient.prompt(prompt)
                .call()
                .chatResponse();

        assert chatResponse != null;

        boolean awaitingDecision = ToolCallDecisions.isAwaitingDecision(chatResponse);
        String content;
        if (awaitingDecision) {
            // 获取需要审批的工具 key
            List<String> toolCallKeyOfApprove = ToolCallDecisions.awaitingDecision(chatResponse);
            // 获取全部工具 key. 此处的集合数量一定是大于或等于 toolCallKeyOfApprove
            List<String> toolCallKeys = ToolCallDecisions.toolCallKeys(chatResponse.getResult().getOutput());

            assert toolCallKeys.size() >= toolCallKeyOfApprove.size();

            List<ToolCallDecision> decisions = toolCallKeys.stream().map(ToolCallDecision::allow)
                    .toList();

            prompt = prompt.mutate()
                    .chatOptions(ToolCallingChatOptions.builder()
                            .toolCallbacks(ToolCallbacks.from(new TreeReadTool()))
                            .build())
                    .build();
            ToolExecutionResult toolExecutionResult = toolCallingManager.executeToolCalls(prompt, chatResponse, new ToolCallDecisions(decisions));

            content = myChatClient.prompt()
                    .messages(toolExecutionResult.conversationHistory())
                    .call()
                    .content();
        } else {
            assert chatResponse.getResult() != null;
            content = chatResponse.getResult().getOutput().getText();
        }
        System.out.println("content = " + content);
    }

}
