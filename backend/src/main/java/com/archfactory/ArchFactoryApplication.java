package com.archfactory;

import com.archfactory.config.ArchFactoryProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(ArchFactoryProperties.class)
public class ArchFactoryApplication {

    public static void main(String[] args) {
        SpringApplication.run(ArchFactoryApplication.class, args);
    }
}
