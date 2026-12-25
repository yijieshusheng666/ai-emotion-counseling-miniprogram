package com.aimindcare.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 咨询师端与管理端独立账号体系（不与用户端互通）。
 * 用户端仍以设备标识建立匿名会话，符合文档“不强制实名”的要求。
 */
@Entity
@Table(name = "account", uniqueConstraints = {
        @UniqueConstraint(name = "uk_account_username", columnNames = "username")
})
@Getter
@Setter
@NoArgsConstructor
public class Account {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 60)
    private String username;

    @Column(name = "password_hash", nullable = false, length = 200)
    private String passwordHash;

    /** COUNSELOR / CENTER_ADMIN / CRISIS_SPECIALIST / SYSTEM_ADMIN */
    @Column(nullable = false, length = 30)
    private String role;

    @Column(name = "counselor_id")
    private Long counselorId;

    @Column(name = "org_id")
    private Long orgId;

    @Column(name = "display_name", length = 100)
    private String displayName;

    @Column(nullable = false, length = 20)
    private String status = "ACTIVE";
}
