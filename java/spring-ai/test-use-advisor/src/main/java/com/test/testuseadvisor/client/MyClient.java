package com.test.testuseadvisor.client;

import com.test.testuseadvisor.advisor.TokenUsageAdvisor;
import com.test.testuseadvisor.tool.TreeReadTool;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MyClient {

    @Bean
    public ChatClient myChatClient(ChatClient.Builder builder, TreeReadTool tool) {
        // 默认注册 ToolCallingAdvisor
        return builder
                .defaultTools(tool)
                .defaultAdvisors(new TokenUsageAdvisor())
                .build();
    }

}
