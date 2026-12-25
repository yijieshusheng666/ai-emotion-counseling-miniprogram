package com.aimindcare.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "counselor", indexes = {
        @Index(name = "idx_counselor_org", columnList = "org_id")
})
@Getter
@Setter
@NoArgsConstructor
public class Counselor {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String name;

    @Column(name = "org_id", nullable = false)
    private Long orgId;

    /** 资质/职称 */
    @Column(nullable = false, length = 100)
    private String title;

    /** 擅长领域，逗号分隔 */
    @Column(length = 500)
    private String expertise;

    /** 咨询方式：面询、视频、文字，逗号分隔 */
    @Column(length = 200)
    private String methods;

    /** 简介（FR-03-02 / 核心功能详述 4） */
    @Column(length = 2000)
    private String intro;

    /** 受训背景 */
    @Column(length = 2000)
    private String training;

    /** 咨询取向 */
    @Column(length = 500)
    private String approach;

    /** ACTIVE / PENDING / REJECTED / SUSPENDED */
    @Column(nullable = false, length = 20)
    private String status = "ACTIVE";
}
