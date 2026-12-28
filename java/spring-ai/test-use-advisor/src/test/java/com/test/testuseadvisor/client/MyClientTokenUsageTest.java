package com.test.testuseadvisor.client;

import com.test.testuseadvisor.TestUseAdvisorApplication;
import com.test.testuseadvisor.advisor.TokenUsageAdvisor;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import reactor.core.publisher.Flux;

import java.util.List;

@SpringBootTest(classes = TestUseAdvisorApplication.class)
public class MyClientTokenUsageTest {

    private static final Logger log = LoggerFactory.getLogger(MyClientTokenUsageTest.class);

    @Autowired
    private ChatClient chatClient;

    @Test
    public void testTokeUsage() {
        String content = chatClient.prompt("你好呀，嘿嘿嘿嘿嘿")
                .call().content();
        log.info("同步统计结束，输出内容为: {}", content);

        Flux<String> contentStream = chatClient.prompt("你好呀,哈哈哈")
                .stream()
                .content();

        List<String> block = contentStream.collectList().block();
        log.info("异步统计结束，输出内容: {}", block);
    }

}
