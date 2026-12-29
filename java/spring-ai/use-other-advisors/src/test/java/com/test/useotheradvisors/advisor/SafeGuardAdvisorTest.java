package com.test.useotheradvisors.advisor;

import com.test.useotheradvisors.UseOtherAdvisorsApplication;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.SafeGuardAdvisor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

@SpringBootTest(classes = UseOtherAdvisorsApplication.class)
public class SafeGuardAdvisorTest {

    @Autowired
    private ChatClient chatClient;

    @Test
    public void testSafeGuard() {
        String content = chatClient.prompt("你好呀")
                .advisors(new SafeGuardAdvisor(List.of("你好")))
                .call().content();

        System.out.println(content);
    }

}
