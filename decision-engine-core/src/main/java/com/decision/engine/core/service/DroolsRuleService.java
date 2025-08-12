package com.decision.engine.core.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.kie.api.KieBase;
import org.kie.api.KieServices;
import org.kie.api.builder.KieBuilder;
import org.kie.api.builder.KieFileSystem;
import org.kie.api.builder.Message;
import org.kie.api.builder.Results;
import org.kie.api.io.ResourceType;
import org.kie.api.runtime.KieContainer;
import org.kie.api.runtime.KieSession;
import org.kie.internal.io.ResourceFactory;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.HashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Drools规则引擎服务
 */
@Service
public class DroolsRuleService {

    private static final Logger log = LoggerFactory.getLogger(DroolsRuleService.class);

    private final Map<String, KieContainer> kieContainerCache = new ConcurrentHashMap<>();
    private final KieServices kieServices = KieServices.Factory.get();

    /**
     * 执行规则
     *
     * @param ruleContent 规则内容
     * @param facts      事实对象
     * @return 执行结果
     */
    public Map<String, Object> executeRule(String ruleContent, Map<String, Object> facts) {
        try {
            // 生成规则文件
            String ruleFile = generateRuleFile(ruleContent);
            
            // 获取或创建KieContainer
            KieContainer kieContainer = getOrCreateKieContainer(ruleFile);
            
            // 创建KieSession
            KieSession kieSession = kieContainer.newKieSession();
            
            try {
                // 插入整个Map作为事实
                kieSession.insert(facts);
                
                // 执行规则
                kieSession.fireAllRules();
                
                // 获取结果
                return extractResults(kieSession, facts);
                
            } finally {
                kieSession.dispose();
            }
            
        } catch (Exception e) {
            log.error("执行规则失败", e);
            throw new RuntimeException("规则执行失败: " + e.getMessage(), e);
        }
    }

    /**
     * 生成规则文件
     */
    private String generateRuleFile(String ruleContent) {
        return "package com.decision.engine.rules;\n\n" +
               "import java.util.Map;\n" +
               "import java.util.HashMap;\n\n" +
               ruleContent;
    }

    /**
     * 获取或创建KieContainer
     */
    private KieContainer getOrCreateKieContainer(String ruleContent) {
        String cacheKey = generateCacheKey(ruleContent);
        
        return kieContainerCache.computeIfAbsent(cacheKey, key -> {
            try {
                KieFileSystem kfs = kieServices.newKieFileSystem();
                kfs.write(ResourceFactory.newByteArrayResource(ruleContent.getBytes())
                        .setTargetPath("src/main/resources/rules/decision_rule.drl")
                        .setResourceType(ResourceType.DRL));
                
                KieBuilder kieBuilder = kieServices.newKieBuilder(kfs);
                kieBuilder.buildAll();
                
                Results results = kieBuilder.getResults();
                if (results.hasMessages(Message.Level.ERROR)) {
                    throw new RuntimeException("规则编译失败: " + results.getMessages());
                }
                
                return kieServices.newKieContainer(kieBuilder.getKieModule().getReleaseId());
                
            } catch (Exception e) {
                log.error("创建KieContainer失败", e);
                throw new RuntimeException("创建规则容器失败: " + e.getMessage(), e);
            }
        });
    }

    /**
     * 生成缓存键
     */
    private String generateCacheKey(String ruleContent) {
        return String.valueOf(ruleContent.hashCode());
    }

    /**
     * 提取执行结果
     */
    private Map<String, Object> extractResults(KieSession kieSession, Map<String, Object> originalFacts) {
        Map<String, Object> results = new HashMap<>(originalFacts);
        
        // 从session中获取更新的事实
        kieSession.getObjects().forEach(obj -> {
            if (obj instanceof Map) {
                @SuppressWarnings("unchecked")
                Map<String, Object> updatedFacts = (Map<String, Object>) obj;
                results.putAll(updatedFacts);
            }
        });
        
        return results;
    }

    /**
     * 清除缓存
     */
    public void clearCache() {
        kieContainerCache.clear();
        log.info("规则引擎缓存已清除");
    }

    /**
     * 获取缓存大小
     */
    public int getCacheSize() {
        return kieContainerCache.size();
    }
} 