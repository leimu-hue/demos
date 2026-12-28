package com.test.testusemodelstructureoutput;

import com.test.testusemodelstructureoutput.model.Animal;
import com.test.testusemodelstructureoutput.model.Animals;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.ai.util.JacksonUtils;
import org.springframework.ai.util.json.schema.JsonSchemaGenerator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.ParameterizedTypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.List;
import java.util.Map;

@SpringBootTest(classes = TestUseModelStructureOutputApplication.class)
public class StructureOutputTest {

    private static final Log logger = LogFactory.getLog(StructureOutputTest.class);

    @Autowired
    private ChatClient chatClient;

    @Test
    public void testOutput() {
        Animal entity = chatClient.prompt("帮我生成一种随机动物")
                .call()
                .entity(Animal.class);
        assert entity != null;
        logger.info("name = " + entity.name());
    }

    @Test
    public void testArrayOutput() {
        List<Animal> animals = chatClient.prompt("帮我生成三种动物")
                .call()
                .entity(new ParameterizedTypeReference<>() {
                });
        assert animals != null;
    }

    @Test
    public void testMapOutput() {
        BeanOutputConverter<Map<String, Animals>> converter =
                new BeanOutputConverter<>(new ParameterizedTypeReference<Map<String, Animals>>() {}) {
                    @Override
                    protected @NonNull String generateSchema() {
                        ObjectNode root = (ObjectNode) JacksonUtils.getDefaultJsonMapper()
                                .readTree(super.generateSchema());   // {"$schema": ..., "type": "object"}
                        JsonNode valueSchema = JacksonUtils.getDefaultJsonMapper()
                                .readTree(JsonSchemaGenerator.generateForType(Animals.class));
                        ((ObjectNode) valueSchema).remove("$schema");
                        root.set("additionalProperties", valueSchema);
                        return root.toPrettyString();
                    }
                };

        Map<String, Animals> groups = chatClient.prompt("猫、🐏、老虎、狮子、鸵鸟。按食性给上述动物分组")
                .call()
                .entity(new ParameterizedTypeReference<Map<String, Animals>>() {

                });
        assert groups != null;
    }

}
