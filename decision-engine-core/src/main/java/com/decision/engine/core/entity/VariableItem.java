package com.decision.engine.core.entity;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;

import javax.persistence.*;

/**
 * 变量项实体
 * 变量集中的具体变量
 */
@Getter
@Setter
@Entity
@Table(name = "variable_item")
@EqualsAndHashCode(of = "id")
public class VariableItem extends BaseEntity {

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
    @Column(nullable = false)
    private String code;

    /**
     * 变量类型
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private VariableType type;

    /**
     * 变量值
     */
    @Column(length = 1000)
    private String value;

    /**
     * 是否必填
     */
    @Column(nullable = false)
    private Boolean required = false;

    /**
     * 排序
     */
    @Column(nullable = false)
    private Integer sortOrder = 0;

    public enum VariableType {
        STRING,     // 字符串
        INTEGER,    // 整数
        DECIMAL,    // 小数
        BOOLEAN,    // 布尔值
        DATE,       // 日期
        OBJECT      // 对象
    }
}
