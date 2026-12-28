package com.decision.engine.core.entity;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;

import javax.persistence.*;

/**
 * 变量定义实体
 * 用于变量超市，定义所有可用的变量
 */
@Getter
@Setter
@Entity
@Table(name = "variable_definition")
@EqualsAndHashCode(of = "id")
public class VariableDefinition extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * 变量名称
     */
    @Column(nullable = false)
    private String name;

    /**
     * 变量编码
     */
    @Column(nullable = false, unique = true)
    private String code;

    /**
     * 变量类型：STRING, INTEGER, DECIMAL, BOOLEAN, DATE, OBJECT
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private VariableType type;

    /**
     * 变量描述
     */
    @Column(length = 500)
    private String description;

    /**
     * 默认值
     */
    @Column(length = 1000)
    private String defaultValue;

    /**
     * 是否必填
     */
    @Column(nullable = false)
    private Boolean required = false;

    /**
     * 数据来源：INPUT-输入参数，CALCULATED-计算得出，EXTERNAL-外部接口
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DataSource dataSource = DataSource.INPUT;

    /**
     * 计算公式（当dataSource为CALCULATED时使用）
     */
    @Column(length = 2000)
    private String formula;

    /**
     * 外部接口URL（当dataSource为EXTERNAL时使用）
     */
    @Column(length = 500)
    private String externalUrl;

    public enum VariableType {
        STRING,     // 字符串
        INTEGER,    // 整数
        DECIMAL,    // 小数
        BOOLEAN,    // 布尔值
        DATE,       // 日期
        OBJECT      // 对象
    }

    public enum DataSource {
        INPUT,      // 输入参数
        CALCULATED, // 计算得出
        EXTERNAL    // 外部接口
    }
}
