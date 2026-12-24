package com.test.testusetools.test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.test.testusetools.TestUseToolsApplication;
import com.test.testusetools.client.MyChatClient;
import com.test.testusetools.tools.WeatherTool;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

@SpringBootTest(classes = TestUseToolsApplication.class)
public class MyClientTest {

    @Autowired
    @Qualifier("weatherChatClient")
    private ChatClient myChatClient;

    @Autowired
    private ToolCallingManager toolCallingManager;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    public void test01() {
        String content = myChatClient.prompt("北京的天气怎么样")
                .call()
                .content();
        System.out.println("content = " + content);
    }

    @Test
    public void getToolMessage() throws JsonProcessingException {
        ToolCallingChatOptions options = ToolCallingChatOptions.builder()
                .toolCallbacks(ToolCallbacks.from(new WeatherTool()))
                .build();
        List<ToolDefinition> defs = toolCallingManager.resolveToolDefinitions(options);

        System.out.println(objectMapper.writeValueAsString(defs));
    }

}
