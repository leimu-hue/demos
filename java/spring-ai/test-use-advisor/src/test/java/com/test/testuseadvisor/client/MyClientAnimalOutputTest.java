package com.test.testuseadvisor.client;

import com.test.testuseadvisor.TestUseAdvisorApplication;
import com.test.testuseadvisor.record.Animal;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.ParameterizedTypeReference;

import java.util.List;

/**
 * 测试结构化输出
 */
@SpringBootTest(classes = TestUseAdvisorApplication.class)
public class MyClientAnimalOutputTest {

    @Autowired
    private ChatClient chatClient;

    @Test
    public void test01() {

        String message = """
                ‘周末，小朋友小明跟着爸爸妈妈去动物园玩。一进门，他先看到了大熊猫，正抱着竹子啃得津津有味。往前走，一只长颈鹿伸着长长的脖子，
                从高处吃树叶。接着，小明听到一阵吼声，原来是狮子在晒太阳。路过水池时，
                几只企鹅摇摇摆摆地走来走去，特别可爱。最后，他看到树上荡来荡去的猴子，还朝游客做鬼脸。小明开心极了，说下次还要来。’
                从上述文本，有几个动物？
                """;

        List<Animal> animals = chatClient.prompt(message)
                .call()
                .entity(new ParameterizedTypeReference<>() {
                }, ChatClient.EntityParamSpec::validateSchema);

        assert animals != null;

        System.out.println("size = " + animals.size());
    }

}
