package com.test.testusetools.client;

import com.test.testusetools.tools.TreeReadTool;
import com.test.testusetools.tools.WeatherTool;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MyChatClient {

    @Bean
    public ChatClient weatherChatClient(ChatClient.Builder builder, WeatherTool weatherTool) {
        return builder.defaultTools(weatherTool)
                .build();
    }

    @Bean
    public ChatClient treeReadChatClient(ChatClient.Builder builder, TreeReadTool tool) {
        return builder.defaultTools(tool)
                .build();
    }

}
