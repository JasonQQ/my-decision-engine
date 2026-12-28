package com.decision.engine.api.dto;

import com.decision.engine.core.domain.DecisionOutcome;
import com.decision.engine.core.domain.ValidationProblem;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * 决策响应DTO. Used both for successful/async responses and for error responses.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DecisionResponse {

    /** 请求ID */
    private String requestId;

    /** 策略工程ID */
    private Long projectId;

    /** 决策环境 */
    private String environment;

    /** SUCCESS / FAILED / PROCESSING */
    private String status;

    /** 决策结果（仅 SUCCESS） */
    private Map<String, Object> result;

    /** 稳定的机器可读错误码 */
    private String errorCode;

    /** 面向调用方的错误信息（不含内部堆栈） */
    private String errorMessage;

    /** 字段级校验问题（仅校验失败时） */
    private List<ValidationProblem> errors;

    /** 触发规则条数 */
    private Integer firedRules;

    /** 执行耗时（毫秒） */
    private Long durationMs;

    /** 执行所用的策略版本 */
    private String strategyReleaseId;
    private String strategyVersion;

    /** 响应生成时间 */
    private Instant responseTime;

    public static DecisionResponse from(DecisionOutcome outcome) {
        return DecisionResponse.builder()
                .requestId(outcome.requestId())
                .projectId(outcome.projectId())
                .environment(outcome.environment())
                .status(outcome.status().name())
                .result(outcome.result())
                .errorCode(outcome.errorCode() == null ? null : outcome.errorCode().name())
                .errorMessage(outcome.errorMessage())
                .firedRules(outcome.firedRules())
                .durationMs(outcome.durationMs())
                .strategyReleaseId(outcome.strategyReleaseId())
                .strategyVersion(outcome.strategyVersion())
                .responseTime(Instant.now())
                .build();
    }
}
