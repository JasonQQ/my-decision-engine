package com.decision.engine.core.entity;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;

import javax.persistence.*;

/**
 * 策略逻辑实体
 * 策略包中包含的可执行策略逻辑
 */
@Getter
@Setter
@Entity
@Table(name = "strategy_logic")
@EqualsAndHashCode(of = "id")
public class StrategyLogic extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * 策略逻辑名称
     */
    @Column(nullable = false)
    private String name;

    /**
     * 策略逻辑编码
     */
    @Column(nullable = false)
    private String code;

    /**
     * 策略逻辑描述
     */
    @Column(length = 500)
    private String description;

    /**
     * 策略逻辑类型：RULE-规则逻辑，FUNCTION-函数逻辑，DECISION-决策逻辑
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private LogicType type;

    /**
     * 策略逻辑内容（Drools规则、函数代码等）
     */
    @Column(length = 5000)
    private String content;

    /**
     * 执行优先级
     */
    @Column(nullable = false)
    private Integer priority = 0;

    /**
     * 是否启用
     */
    @Column(nullable = false)
    private Boolean enabled = true;

    /**
     * 输入参数定义（JSON格式）
     */
    @Column(length = 2000)
    private String inputParams;

    /**
     * 输出参数定义（JSON格式）
     */
    @Column(length = 2000)
    private String outputParams;

    /**
     * 执行条件
     */
    @Column(length = 1000)
    private String condition;

    /**
     * 超时时间（秒）
     */
    private Integer timeout;

    /**
     * 重试次数
     */
    @Column(nullable = false)
    private Integer retryCount = 0;

    public enum LogicType {
        RULE,       // 规则逻辑
        FUNCTION,   // 函数逻辑
        DECISION    // 决策逻辑
    }
}
