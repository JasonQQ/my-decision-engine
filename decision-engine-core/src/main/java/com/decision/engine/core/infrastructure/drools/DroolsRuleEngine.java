package com.decision.engine.core.infrastructure.drools;

import com.decision.engine.core.domain.Checksums;
import com.decision.engine.core.domain.StrategyRule;
import com.decision.engine.core.domain.ValidationProblem;
import com.decision.engine.core.domain.ValueCopier;
import com.decision.engine.core.domain.exception.DecisionEngineException;
import com.decision.engine.core.domain.exception.RuleCompilationException;
import com.decision.engine.core.domain.exception.RuleExecutionException;
import com.decision.engine.core.domain.exception.RuleExecutionLimitExceededException;
import com.decision.engine.core.port.CompiledRule;
import com.decision.engine.core.port.RuleEngine;
import com.decision.engine.core.port.RuleExecutionResult;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.RemovalCause;
import com.github.benmanes.caffeine.cache.stats.CacheStats;
import org.kie.api.KieServices;
import org.kie.api.builder.KieBuilder;
import org.kie.api.builder.KieFileSystem;
import org.kie.api.builder.Message;
import org.kie.api.builder.ReleaseId;
import org.kie.api.builder.Results;
import org.kie.api.io.ResourceType;
import org.kie.api.runtime.KieContainer;
import org.kie.api.runtime.KieSession;
import org.kie.internal.io.ResourceFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Drools-backed rule engine with a bounded, content-addressed compilation cache.
 *
 * <p>Design notes:</p>
 * <ul>
 *   <li>Cache keys are SHA-256 fingerprints of the normalised DRL (not {@code hashCode()}),
 *       so collisions cannot execute the wrong rule.</li>
 *   <li>Every compiled rule gets its own Kie release id derived from the fingerprint. Drools
 *       keeps built KieModules in a JVM-global repository keyed by release id, so reusing the
 *       default release id (as the original code did) would silently return the first compiled
 *       rule for every later rule.</li>
 *   <li>The cache is bounded by size and idle time. Evicted modules are removed from the Kie
 *       repository to release memory.</li>
 *   <li>Every execution uses a fresh KieSession and a defensive copy of the facts, so
 *       concurrent requests never share mutable state.</li>
 *   <li>{@code fireAllRules(maxFirings)} is always bounded: a non-terminating rule set fails
 *       instead of pinning a request thread forever.</li>
 * </ul>
 */
public class DroolsRuleEngine implements RuleEngine {

    private static final Logger log = LoggerFactory.getLogger(DroolsRuleEngine.class);
    private static final Pattern PACKAGE_DECLARATION =
            Pattern.compile("(?m)^\\s*package\\s+[A-Za-z_][A-Za-z0-9_.]*\\s*;");
    private static final Pattern SAFE_FILE_NAME = Pattern.compile("[^A-Za-z0-9_.-]");

    private final KieServices kieServices = KieServices.Factory.get();
    private final Cache<String, CompiledRule> cache;

    public DroolsRuleEngine(int cacheSize, Duration cacheTtl) {
        if (cacheSize < 1) {
            throw new IllegalArgumentException("cacheSize must be >= 1");
        }
        Caffeine<String, CompiledRule> builder = Caffeine.newBuilder()
                .maximumSize(cacheSize)
                .recordStats()
                .removalListener((String fingerprint, CompiledRule rule, RemovalCause cause) -> {
                    if (rule instanceof DroolsCompiledRule droolsRule && cause.wasEvicted()) {
                        kieServices.getRepository().removeKieModule(droolsRule.releaseId());
                    }
                });
        if (cacheTtl != null && !cacheTtl.isZero() && !cacheTtl.isNegative()) {
            builder.expireAfterAccess(cacheTtl);
        }
        this.cache = builder.build();
    }

    @Override
    public CompiledRule compile(StrategyRule rule) {
        if (rule == null || rule.content() == null || rule.content().isBlank()) {
            throw new RuleCompilationException(List.of(
                    new ValidationProblem("content", "rule content must not be blank")));
        }
        String drl = normaliseDrl(rule.content());
        String fingerprint = Checksums.sha256Hex(rule.code() + "\n" + drl);
        try {
            return cache.get(fingerprint, key -> compileFresh(key, rule.code(), drl));
        } catch (RuleCompilationException e) {
            throw e;
        } catch (DecisionEngineException e) {
            throw e;
        } catch (RuntimeException e) {
            log.error("Unexpected error compiling rule {}", rule.code(), e);
            throw new RuleCompilationException("rule compilation failed: " + e.getMessage());
        }
    }

    private CompiledRule compileFresh(String fingerprint, String ruleCode, String drl) {
        ReleaseId releaseId = kieServices.newReleaseId(
                "com.decision.engine", "rule-" + fingerprint.substring(0, 16), fingerprint);

        // A module with this exact content may already exist in the Kie repository after cache
        // eviction; reuse it instead of rebuilding (Drools rejects duplicate release ids).
        if (kieServices.getRepository().getKieModule(releaseId) == null) {
            KieFileSystem kieFileSystem = kieServices.newKieFileSystem();
            kieFileSystem.generateAndWritePomXML(releaseId);
            String fileName = SAFE_FILE_NAME.matcher(ruleCode).replaceAll("_");
            kieFileSystem.write(ResourceFactory
                    .newByteArrayResource(drl.getBytes(StandardCharsets.UTF_8))
                    .setTargetPath("src/main/resources/rules/" + fileName + ".drl")
                    .setResourceType(ResourceType.DRL));

            KieBuilder kieBuilder = kieServices.newKieBuilder(kieFileSystem);
            kieBuilder.buildAll();
            Results results = kieBuilder.getResults();
            if (results.hasMessages(Message.Level.ERROR)) {
                List<ValidationProblem> problems = new ArrayList<>();
                for (Message message : results.getMessages(Message.Level.ERROR)) {
                    problems.add(new ValidationProblem(
                            "rules[" + ruleCode + "].content",
                            formatMessage(message)));
                }
                kieServices.getRepository().removeKieModule(releaseId);
                throw new RuleCompilationException(problems);
            }
        }
        KieContainer container = kieServices.newKieContainer(releaseId);
        return new DroolsCompiledRule(fingerprint, ruleCode, releaseId, container);
    }

    @Override
    public RuleExecutionResult execute(CompiledRule compiledRule,
                                       Map<String, Object> facts,
                                       int maxFirings) {
        if (!(compiledRule instanceof DroolsCompiledRule rule)) {
            throw new IllegalArgumentException("Unsupported compiled rule type: " + compiledRule);
        }
        if (maxFirings <= 0) {
            throw new IllegalArgumentException("maxFirings must be positive");
        }
        KieSession session = null;
        try {
            session = rule.kieContainer().newKieSession();
            Map<String, Object> workingFacts = ValueCopier.mutableDeepCopy(facts);
            session.insert(workingFacts);
            int fired = session.fireAllRules(maxFirings);
            if (fired >= maxFirings) {
                throw new RuleExecutionLimitExceededException(rule.ruleCode(), maxFirings);
            }
            Map<String, Object> results = extractResults(session, workingFacts);
            return new RuleExecutionResult(results, fired);
        } catch (DecisionEngineException e) {
            throw e;
        } catch (RuntimeException e) {
            log.warn("Rule execution failed, ruleCode={}", rule.ruleCode(), e);
            throw new RuleExecutionException(rule.ruleCode(), "rule execution failed", e);
        } finally {
            if (session != null) {
                session.dispose();
            }
        }
    }

    private Map<String, Object> extractResults(KieSession session, Map<String, Object> workingFacts) {
        Map<String, Object> results = new LinkedHashMap<>(workingFacts);
        for (Object object : session.getObjects()) {
            if (object instanceof Map<?, ?> map) {
                for (Map.Entry<?, ?> entry : map.entrySet()) {
                    if (entry.getKey() instanceof String key) {
                        results.put(key, entry.getValue());
                    }
                }
            }
        }
        return new HashMap<>(results);
    }

    /**
     * Rules may be complete DRL files or fragments. Fragments get the package/import prelude
     * that the original engine injected; complete files are compiled untouched.
     */
    private String normaliseDrl(String content) {
        if (PACKAGE_DECLARATION.matcher(content).find()) {
            return content;
        }
        return "package com.decision.engine.rules;\n\n"
                + "import java.util.Map;\n"
                + "import java.util.HashMap;\n\n"
                + content;
    }

    private String formatMessage(Message message) {
        StringBuilder builder = new StringBuilder(message.getText());
        if (message.getLine() > 0) {
            builder.append(" (line ").append(message.getLine());
            if (message.getColumn() > 0) {
                builder.append(", column ").append(message.getColumn());
            }
            builder.append(')');
        }
        return builder.toString();
    }

    @Override
    public int cacheSize() {
        cache.cleanUp();
        return (int) cache.estimatedSize();
    }

    public CacheStats cacheStats() {
        return cache.stats();
    }

    @Override
    public void clearCache() {
        cache.invalidateAll();
        cache.cleanUp();
    }
}
