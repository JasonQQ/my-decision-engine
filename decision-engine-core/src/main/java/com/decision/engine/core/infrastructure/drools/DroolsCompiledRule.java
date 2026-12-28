package com.decision.engine.core.infrastructure.drools;

import com.decision.engine.core.port.CompiledRule;
import org.kie.api.builder.ReleaseId;
import org.kie.api.runtime.KieContainer;

/**
 * Thread-safe handle around a KieContainer. {@code newKieSession()} creates an isolated session
 * per execution, so the container can be shared by all threads.
 */
record DroolsCompiledRule(
        String fingerprint,
        String ruleCode,
        ReleaseId releaseId,
        KieContainer kieContainer) implements CompiledRule {
}
