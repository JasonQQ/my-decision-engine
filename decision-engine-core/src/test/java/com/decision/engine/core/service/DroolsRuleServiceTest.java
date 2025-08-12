package com.decision.engine.core.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.Map;

/**
 * DroolsRuleService测试类
 */
public class DroolsRuleServiceTest {

    private DroolsRuleService droolsRuleService;

    @BeforeEach
    public void setUp() {
        droolsRuleService = new DroolsRuleService();
    }

    @Test
    public void testBasicRuleExecution() {
        // 创建一个简单的规则
        String ruleContent = 
            "rule \"test_rule\"\n" +
            "when\n" +
            "    $map : Map()\n" +
            "    eval($map.get(\"age\") != null && (Integer)$map.get(\"age\") >= 18)\n" +
            "then\n" +
            "    $map.put(\"status\", \"ADULT\");\n" +
            "    $map.put(\"message\", \"User is an adult\");\n" +
            "end";

        // 准备测试数据
        Map<String, Object> facts = new HashMap<>();
        facts.put("age", 25);
        facts.put("name", "John");

        // 执行规则
        Map<String, Object> result = droolsRuleService.executeRule(ruleContent, facts);

        // 验证结果
        assertNotNull(result);
        assertEquals("ADULT", result.get("status"));
        assertEquals("User is an adult", result.get("message"));
        assertEquals(25, result.get("age"));
        assertEquals("John", result.get("name"));
    }

    @Test
    public void testRuleWithMultipleConditions() {
        // 创建一个更复杂的规则
        String ruleContent = 
            "rule \"credit_score_rule\"\n" +
            "when\n" +
            "    $map : Map()\n" +
            "    eval($map.get(\"creditScore\") != null && (Integer)$map.get(\"creditScore\") >= 700)\n" +
            "    eval($map.get(\"income\") != null && (Double)$map.get(\"income\") >= 50000.0)\n" +
            "then\n" +
            "    $map.put(\"loanApproved\", true);\n" +
            "    $map.put(\"interestRate\", 3.5);\n" +
            "    $map.put(\"maxAmount\", 500000);\n" +
            "end\n" +
            "\n" +
            "rule \"low_credit_rule\"\n" +
            "when\n" +
            "    $map : Map()\n" +
            "    eval($map.get(\"creditScore\") != null && (Integer)$map.get(\"creditScore\") < 600)\n" +
            "then\n" +
            "    $map.put(\"loanApproved\", false);\n" +
            "    $map.put(\"reason\", \"Credit score too low\");\n" +
            "end";

        // 准备测试数据 - 高信用分数
        Map<String, Object> highCreditFacts = new HashMap<>();
        highCreditFacts.put("creditScore", 750);
        highCreditFacts.put("income", 75000.0);
        highCreditFacts.put("name", "Alice");

        // 执行规则
        Map<String, Object> highCreditResult = droolsRuleService.executeRule(ruleContent, highCreditFacts);

        // 验证高信用分数结果
        assertNotNull(highCreditResult);
        assertEquals(true, highCreditResult.get("loanApproved"));
        assertEquals(3.5, highCreditResult.get("interestRate"));
        assertEquals(500000, highCreditResult.get("maxAmount"));

        // 准备测试数据 - 低信用分数
        Map<String, Object> lowCreditFacts = new HashMap<>();
        lowCreditFacts.put("creditScore", 550);
        lowCreditFacts.put("income", 40000.0);
        lowCreditFacts.put("name", "Bob");

        // 执行规则
        Map<String, Object> lowCreditResult = droolsRuleService.executeRule(ruleContent, lowCreditFacts);

        // 验证低信用分数结果
        assertNotNull(lowCreditResult);
        assertEquals(false, lowCreditResult.get("loanApproved"));
        assertEquals("Credit score too low", lowCreditResult.get("reason"));
    }

    @Test
    public void testCacheFunctionality() {
        String ruleContent = "rule \"cache_test\" when $map : Map() then $map.put(\"cached\", true); end";
        
        Map<String, Object> facts = new HashMap<>();
        facts.put("test", "value");

        // 第一次执行
        Map<String, Object> result1 = droolsRuleService.executeRule(ruleContent, facts);
        assertNotNull(result1);
        assertEquals(true, result1.get("cached"));

        // 第二次执行（应该使用缓存）
        Map<String, Object> result2 = droolsRuleService.executeRule(ruleContent, facts);
        assertNotNull(result2);
        assertEquals(true, result2.get("cached"));

        // 验证缓存大小
        assertTrue(droolsRuleService.getCacheSize() > 0);

        // 清除缓存
        droolsRuleService.clearCache();
        assertEquals(0, droolsRuleService.getCacheSize());
    }
} 