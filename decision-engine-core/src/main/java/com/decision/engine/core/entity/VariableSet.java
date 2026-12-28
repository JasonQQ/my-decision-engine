package com.decision.engine.core.entity;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;

import javax.persistence.*;
import java.util.List;

/**
 * 变量集实体
 * 策略中使用的变量集合
 */
@Getter
@Setter
@Entity
@Table(name = "variable_set")
@EqualsAndHashCode(of = "id")
public class VariableSet extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * 变量集名称
     */
    @Column(nullable = false)
    private String name;

    /**
     * 变量集编码
     */
    @Column(nullable = false, unique = true)
    private String code;

    /**
     * 变量集描述
     */
    @Column(length = 500)
    private String description;

    /**
     * 变量集类型：INPUT-输入变量，OUTPUT-输出变量，INTERMEDIATE-中间变量
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private VariableSetType type;

    /**
     * 变量列表
     */
    @OneToMany(cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @JoinColumn(name = "variable_set_id")
    private List<VariableItem> variables;

    public enum VariableSetType {
        INPUT,          // 输入变量
        OUTPUT,         // 输出变量
        INTERMEDIATE    // 中间变量
    }
}
