package com.test.useotheradvisors.tools;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

public class DirectTools {

    @Tool(name = "echoDirect", description = "Echo the given text directly back to the caller", returnDirect = true)
    public String echoDirect(@ToolParam(description = "Text to echo") String text) {
        return "直接返回：" + text;
    }

}
