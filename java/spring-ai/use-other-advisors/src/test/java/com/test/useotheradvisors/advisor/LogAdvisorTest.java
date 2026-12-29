package com.test.useotheradvisors.advisor;

import com.test.useotheradvisors.UseOtherAdvisorsApplication;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(classes = UseOtherAdvisorsApplication.class)
public class LogAdvisorTest {

    @Autowired
    private ChatClient chatClient;

    @Test
    public void testLogAdvisor() {
        String content = chatClient.prompt("哈哈哈，我想测试一下")
                .advisors(new SimpleLoggerAdvisor())
                .call().content();
        System.out.println(content);
    }

}
