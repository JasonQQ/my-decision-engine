package com.decision.engine.core.entity;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;

import javax.persistence.*;
import java.util.List;

/**
 * 策略流程实体
 * 策略执行流程
 */
@Getter
@Setter
@Entity
@Table(name = "strategy_flow")
@EqualsAndHashCode(of = "id")
public class StrategyFlow extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * 流程名称
     */
    @Column(nullable = false)
    private String name;

    /**
     * 流程编码
     */
    @Column(nullable = false, unique = true)
    private String code;

    /**
     * 流程描述
     */
    @Column(length = 500)
    private String description;

    /**
     * 流程类型：SEQUENTIAL-顺序执行，PARALLEL-并行执行，CONDITIONAL-条件执行
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private FlowType type;

    /**
     * 流程步骤
     */
    @OneToMany(cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @JoinColumn(name = "flow_id")
    private List<FlowStep> steps;

    /**
     * 是否启用
     */
    @Column(nullable = false)
    private Boolean enabled = true;

    /**
     * 执行优先级
     */
    @Column(nullable = false)
    private Integer priority = 0;

    public enum FlowType {
        SEQUENTIAL,  // 顺序执行
        PARALLEL,    // 并行执行
        CONDITIONAL  // 条件执行
    }
}
