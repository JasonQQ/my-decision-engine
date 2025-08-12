package com.decision.engine.core.entity;

import lombok.Data;
import lombok.EqualsAndHashCode;

import javax.persistence.*;

/**
 * 常量定义实体
 * 策略中使用的常量
 */
@Data
@Entity
@Table(name = "constant_definition")
@EqualsAndHashCode(callSuper = false)
public class ConstantDefinition extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * 常量名称
     */
    @Column(nullable = false)
    private String name;

    /**
     * 常量编码
     */
    @Column(nullable = false, unique = true)
    private String code;

    /**
     * 常量值
     */
    @Column(nullable = false, length = 1000)
    private String value;

    /**
     * 常量类型：STRING, INTEGER, DECIMAL, BOOLEAN, DATE
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ConstantType type;

    /**
     * 常量描述
     */
    @Column(length = 500)
    private String description;

    /**
     * 分组
     */
    @Column(length = 100)
    private String group;

    public enum ConstantType {
        STRING,     // 字符串
        INTEGER,    // 整数
        DECIMAL,    // 小数
        BOOLEAN,    // 布尔值
        DATE        // 日期
    }
} 