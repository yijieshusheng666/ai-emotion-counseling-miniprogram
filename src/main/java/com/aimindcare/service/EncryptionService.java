package com.aimindcare.service;

import com.aimindcare.config.AppProperties;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.PosixFilePermission;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.EnumSet;
import java.util.Set;

/**
 * 应用层字段加密（AES-256-GCM）。密钥从独立密钥文件读取，不写入配置文件；
 * 数据库中的 content_enc / summary_enc / snippet_enc / phone_enc / real_name_enc 均为密文。
 */
@Service
public class EncryptionService {
    private static final Logger log = LoggerFactory.getLogger(EncryptionService.class);
    private static final String PREFIX = "enc:v1:";
    private static final int GCM_TAG_BITS = 128;

    private final AppProperties properties;
    private final SecureRandom random = new SecureRandom();
    private SecretKey key;

    public EncryptionService(AppProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    void init() {
        Path path = Paths.get(properties.getEncryption().getKeyPath()).toAbsolutePath().normalize();
        try {
            if (Files.exists(path)) {
                byte[] raw = Base64.getDecoder().decode(Files.readString(path, StandardCharsets.UTF_8).trim());
                key = new javax.crypto.spec.SecretKeySpec(raw, "AES");
            } else {
                Files.createDirectories(path.getParent());
                KeyGenerator generator = KeyGenerator.getInstance("AES");
                generator.init(256, random);
                key = generator.generateKey();
                Files.writeString(path, Base64.getEncoder().encodeToString(key.getEncoded()),
                        StandardCharsets.UTF_8);
                restrictPermissions(path);
            }
            log.info("字段加密密钥已就绪：{}", path);
        } catch (Exception e) {
            throw new IllegalStateException("字段加密密钥初始化失败，服务启动中止（不允许明文写入）", e);
        }
    }

    private void restrictPermissions(Path path) {
        try {
            Set<PosixFilePermission> perms = EnumSet.of(PosixFilePermission.OWNER_READ,
                    PosixFilePermission.OWNER_WRITE);
            Files.setPosixFilePermissions(path, perms);
        } catch (UnsupportedOperationException | IOException ignored) {
            // Windows 文件系统不支持 POSIX 权限，忽略
        }
    }

    public String encrypt(String plain) {
        if (plain == null || plain.isEmpty()) {
            return plain;
        }
        if (plain.startsWith(PREFIX)) {
            return plain;
        }
        try {
            byte[] iv = new byte[12];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] cipherText = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] combined = new byte[iv.length + cipherText.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(cipherText, 0, combined, iv.length, cipherText.length);
            return PREFIX + Base64.getEncoder().encodeToString(combined);
        } catch (Exception e) {
            throw new IllegalStateException("字段加密失败", e);
        }
    }

    public String decrypt(String stored) {
        if (stored == null || stored.isEmpty()) {
            return stored;
        }
        if (!stored.startsWith(PREFIX)) {
            return stored;
        }
        try {
            byte[] combined = Base64.getDecoder().decode(stored.substring(PREFIX.length()));
            byte[] iv = new byte[12];
            byte[] cipherText = new byte[combined.length - 12];
            System.arraycopy(combined, 0, iv, 0, 12);
            System.arraycopy(combined, 12, cipherText, 0, cipherText.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
            return new String(cipher.doFinal(cipherText), StandardCharsets.UTF_8);
        } catch (Exception e) {
            log.warn("字段解密失败，返回占位内容");
            return "[解密失败]";
        }
    }

    public static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("摘要计算失败", e);
        }
    }
}
