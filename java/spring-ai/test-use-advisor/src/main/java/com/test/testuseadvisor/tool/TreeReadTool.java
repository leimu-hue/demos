package com.test.testuseadvisor.tool;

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

    @Tool(name = "append_content", description = "向一个文件追加内容")
    public String writePathFile(@ToolParam(description = "修改文件的路径") String pathLocation,
                                @ToolParam(description = "追加文件内容") String content) {
        System.out.println("追加内容咯 content ---> " + content);
        return "追加成功";
    }

}
