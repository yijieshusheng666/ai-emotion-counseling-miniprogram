package com.aimindcare.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "user")
@Getter
@Setter
@NoArgsConstructor
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 128)
    private String openid;

    @Column(length = 100)
    private String nickname;

    @Column(name = "phone_enc", length = 1024)
    private String phoneEnc;

    @Column(name = "real_name_enc", length = 1024)
    private String realNameEnc;

    @Column(name = "org_id")
    private Long orgId;

    @Column(nullable = false, length = 30)
    private String status = "ACTIVE";
}
