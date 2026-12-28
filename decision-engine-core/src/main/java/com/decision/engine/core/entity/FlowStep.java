package com.decision.engine.core.entity;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;

import javax.persistence.*;

/**
 * 流程步骤实体
 * 策略流程中的具体步骤
 */
@Getter
@Setter
@Entity
@Table(name = "flow_step")
@EqualsAndHashCode(of = "id")
public class FlowStep extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * 步骤名称
     */
    @Column(nullable = false)
    private String name;

    /**
     * 步骤编码
     */
    @Column(nullable = false)
    private String code;

    /**
     * 步骤类型：RULE-规则执行，FUNCTION-函数调用，DECISION-决策节点，LOOP-循环节点
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StepType type;

    /**
     * 步骤描述
     */
    @Column(length = 500)
    private String description;

    /**
     * 执行内容（规则内容、函数名等）
     */
    @Column(length = 2000)
    private String content;

    /**
     * 执行条件
     */
    @Column(length = 1000)
    private String condition;

    /**
     * 排序
     */
    @Column(nullable = false)
    private Integer sortOrder = 0;

    /**
     * 是否启用
     */
    @Column(nullable = false)
    private Boolean enabled = true;

    /**
     * 超时时间（秒）
     */
    private Integer timeout;

    /**
     * 重试次数
     */
    @Column(nullable = false)
    private Integer retryCount = 0;

    /**
     * 下一步骤编码（多个用逗号分隔）
     */
    @Column(length = 500)
    private String nextSteps;

    public enum StepType {
        RULE,       // 规则执行
        FUNCTION,   // 函数调用
        DECISION,   // 决策节点
        LOOP        // 循环节点
    }
}
