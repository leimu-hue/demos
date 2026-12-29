package com.test.useotheradvisors.tools;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

public class OrderTools {

    @Tool(name = "queryOrder", description = "Query order details by order id")
    public String queryOrder(@ToolParam(description = "Order id") String orderId) {
        return "Order " + orderId + " is PAID";
    }

}
