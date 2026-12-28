package com.decision.engine.core.entity;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;

import javax.persistence.*;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 策略工程实体
 * 一个决策场景对应一个策略工程
 */
@Getter
@Setter
@Entity
@Table(name = "strategy_project")
@EqualsAndHashCode(of = "id")
public class StrategyProject extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * 策略工程名称
     */
    @Column(nullable = false, unique = true)
    private String name;

    /**
     * 策略工程描述
     */
    @Column(length = 500)
    private String description;

    /**
     * 策略工程状态：DRAFT-草稿，PUBLISHED-已发布，ARCHIVED-已归档
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ProjectStatus status = ProjectStatus.DRAFT;

    /**
     * 版本号
     */
    @Column(nullable = false)
    private String version = "1.0.0";

    /**
     * 创建人
     */
    @Column(nullable = false)
    private String creator;

    /**
     * 变量超市 - 所有可用的变量定义
     */
    @OneToMany(cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id")
    private List<VariableDefinition> variableDefinitions;

    /**
     * 常量集 - 策略中使用的常量
     */
    @OneToMany(cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id")
    private List<ConstantDefinition> constantDefinitions;

    /**
     * 变量集 - 策略中使用的变量
     */
    @OneToMany(cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id")
    private List<VariableSet> variableSets;

    /**
     * 策略流程 - 策略执行流程
     */
    @OneToMany(cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id")
    private List<StrategyFlow> strategyFlows;

    /**
     * 发布时间
     */
    private LocalDateTime publishedAt;

    /**
     * 发布人
     */
    private String publisher;

    public enum ProjectStatus {
        DRAFT,      // 草稿
        PUBLISHED,  // 已发布
        ARCHIVED    // 已归档
    }
}
