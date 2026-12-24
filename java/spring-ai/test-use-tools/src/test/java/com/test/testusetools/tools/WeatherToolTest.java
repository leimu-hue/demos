package com.test.testusetools.tools;

import com.test.testusetools.TestUseToolsApplication;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(classes = TestUseToolsApplication.class)
public class WeatherToolTest {

    @Autowired
    private WeatherTool weatherTool;

    @Test
    public void testGetWeather() {
        String weather = weatherTool.getWeather("北京");
        System.out.println("weather = " + weather);
    }

}
