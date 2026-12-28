package com.decision.engine.core.entity;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;

import javax.persistence.*;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * 决策结果实体
 * 存储策略执行结果到Redis
 */
@Getter
@Setter
@Entity
@Table(name = "decision_result")
@EqualsAndHashCode(of = "id")
public class DecisionResult extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * 决策请求ID
     */
    @Column(nullable = false, unique = true)
    private String requestId;

    /**
     * 策略工程ID
     */
    @Column(nullable = false)
    private Long projectId;

    /**
     * 策略包ID
     */
    @Column(nullable = false)
    private Long packageId;

    /**
     * 决策场景编码
     */
    @Column(nullable = false)
    private String scenarioCode;

    /**
     * 决策状态：PROCESSING-处理中，SUCCESS-成功，FAILED-失败，TIMEOUT-超时
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DecisionStatus status;

    /**
     * 输入参数（JSON格式）
     */
    @Column(length = 5000)
    private String inputParams;

    /**
     * 输出结果（JSON格式）
     */
    @Column(length = 5000)
    private String outputResult;

    /**
     * 执行时间（毫秒）
     */
    private Long executionTime;

    /**
     * 开始时间
     */
    private LocalDateTime startTime;

    /**
     * 结束时间
     */
    private LocalDateTime endTime;

    /**
     * 错误信息
     */
    @Column(length = 2000)
    private String errorMessage;

    /**
     * 执行步骤详情（JSON格式）
     */
    @Column(length = 5000)
    private String stepDetails;

    /**
     * 客户端IP
     */
    @Column(length = 50)
    private String clientIp;

    /**
     * 用户ID
     */
    @Column(length = 100)
    private String userId;

    /**
     * 业务标识
     */
    @Column(length = 100)
    private String businessId;

    public enum DecisionStatus {
        PROCESSING, // 处理中
        SUCCESS,    // 成功
        FAILED,     // 失败
        TIMEOUT     // 超时
    }
}
