package com.test.useotheradvisors.tools;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

public class TimeTools {

    @Tool(name = "getCurrentTime", description = "Get the current time in a timezone")
    public String getCurrentTime(@ToolParam(description = "Timezone, for example Asia/Shanghai") String timezone) {
        return "2026-12-29 10:00:00 " + timezone;
    }

}
