package com.test.testusetools.tools;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

@Component
public class TreeReadTool {

    @Tool(name = "read_path_files", description = "查看某一个目录下有哪些文件", requiresConfirmation = true
            , returnDirect = true)
    public String readPathFiles(@ToolParam(description = "目录") String path) {
        System.out.println("查询目录咯 path ---> " + path);
        return "a.txt";
    }


}
