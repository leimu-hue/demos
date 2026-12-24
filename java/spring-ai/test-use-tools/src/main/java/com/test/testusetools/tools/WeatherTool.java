package com.test.testusetools.tools;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;

@Component
public class WeatherTool {

    /**
     * 更改 returnDirect 为 true / false 来查看 {@link com.test.testusetools.test.MyClientTest} 测试类变化
     */
    @Tool(name = "get_weather", description = "查询天气", returnDirect = true)
    public String getWeather(@ToolParam(description = "查询天气的地址, 比如: 北京") String location) {
        System.out.println("调用工具中 -----> " + location);
        HttpClient httpClient = HttpClient.newHttpClient();

        HttpRequest request = HttpRequest.newBuilder().GET()
                .uri(URI.create("https://wttr.in/%s?format=3".formatted(URLEncoder.encode(location, StandardCharsets.UTF_8))))
                .build();
        try {
            HttpResponse<String> send = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            return send.body();
        } catch (Exception e) {
            return "接口出错, 请重试";
        }
    }

}
