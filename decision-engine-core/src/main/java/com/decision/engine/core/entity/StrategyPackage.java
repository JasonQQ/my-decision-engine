package com.decision.engine.core.entity;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;

import javax.persistence.*;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 策略包实体
 * 一个策略工程的生效和发布为一个策略包
 */
@Getter
@Setter
@Entity
@Table(name = "strategy_package")
@EqualsAndHashCode(of = "id")
public class StrategyPackage extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * 策略包名称
     */
    @Column(nullable = false)
    private String name;

    /**
     * 策略包编码
     */
    @Column(nullable = false, unique = true)
    private String code;

    /**
     * 策略包描述
     */
    @Column(length = 500)
    private String description;

    /**
     * 关联的策略工程ID
     */
    @Column(nullable = false)
    private Long projectId;

    /**
     * 策略包版本
     */
    @Column(nullable = false)
    private String version;

    /**
     * 策略包状态：DRAFT-草稿，PUBLISHED-已发布，ACTIVE-已生效，INACTIVE-已失效
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PackageStatus status = PackageStatus.DRAFT;

    /**
     * 发布时间
     */
    private LocalDateTime publishedAt;

    /**
     * 发布人
     */
    private String publisher;

    /**
     * 生效时间
     */
    private LocalDateTime effectiveAt;

    /**
     * 失效时间
     */
    private LocalDateTime expiredAt;

    /**
     * 策略逻辑列表
     */
    @OneToMany(cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @JoinColumn(name = "package_id")
    private List<StrategyLogic> strategyLogics;

    /**
     * 部署环境：DEV-开发环境，TEST-测试环境，PROD-生产环境
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Environment environment = Environment.DEV;

    public enum PackageStatus {
        DRAFT,      // 草稿
        PUBLISHED,  // 已发布
        ACTIVE,     // 已生效
        INACTIVE    // 已失效
    }

    public enum Environment {
        DEV,        // 开发环境
        TEST,       // 测试环境
        PROD        // 生产环境
    }
}
