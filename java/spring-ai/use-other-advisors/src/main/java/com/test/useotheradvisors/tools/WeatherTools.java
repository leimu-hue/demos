package com.test.useotheradvisors.tools;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

public class WeatherTools {

    @Tool(name = "getWeather", description = "Get the current weather for a city")
    public String getWeather(@ToolParam(description = "City name, for example Beijing") String city) {
        return city + " 今天晴，25°C";
    }

}
