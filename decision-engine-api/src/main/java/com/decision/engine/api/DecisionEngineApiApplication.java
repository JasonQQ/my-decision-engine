package com.decision.engine.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;

/**
 * 决策引擎API应用启动类
 */
@SpringBootApplication
@ComponentScan(basePackages = {"com.decision.engine"})
public class DecisionEngineApiApplication {

    public static void main(String[] args) {
        SpringApplication.run(DecisionEngineApiApplication.class, args);
    }
} 