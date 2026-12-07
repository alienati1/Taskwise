package com.taskwise.service.notify;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Webhook Secret 的 AES-GCM 加解密(需求 25.6)。密钥来自配置 {@code taskwise.notify.secret-key}
 * (环境变量 NOTIFY_SECRET_KEY,Base64,解码后 16/24/32 字节),不在代码中硬编码。
 * 未配置密钥时应用仍可启动,但加解密时抛 {@link IllegalStateException}。
 * 密文格式:Base64(12 字节随机 IV || 密文 || 16 字节认证标签)。
 */
@Component
public class NotifySecretCipher {

    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final byte[] key;
    private final SecureRandom random = new SecureRandom();

    @Autowired
    public NotifySecretCipher(@Value("${taskwise.notify.secret-key:}") String base64Key) {
        this(base64Key == null || base64Key.isBlank() ? null : Base64.getDecoder().decode(base64Key.trim()));
    }

    public NotifySecretCipher(byte[] key) {
        if (key != null && key.length != 16 && key.length != 24 && key.length != 32) {
            throw new IllegalArgumentException("taskwise.notify.secret-key 解码后必须为 16、24 或 32 字节");
        }
        this.key = key == null ? null : key.clone();
    }

    public String encrypt(String plain) {
        requireKey();
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(TAG_BITS, iv));
            byte[] ct = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] out = new byte[iv.length + ct.length];
            System.arraycopy(iv, 0, out, 0, iv.length);
            System.arraycopy(ct, 0, out, iv.length, ct.length);
            return Base64.getEncoder().encodeToString(out);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Webhook Secret 加密失败", e);
        }
    }

    public String decrypt(String encrypted) {
        requireKey();
        try {
            byte[] in = Base64.getDecoder().decode(encrypted);
            if (in.length <= IV_BYTES) {
                throw new IllegalStateException("Webhook Secret 密文格式非法");
            }
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(TAG_BITS, Arrays.copyOfRange(in, 0, IV_BYTES)));
            return new String(cipher.doFinal(in, IV_BYTES, in.length - IV_BYTES), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("Webhook Secret 解密失败", e);
        }
    }

    private void requireKey() {
        if (key == null) {
            throw new IllegalStateException("未配置 taskwise.notify.secret-key(环境变量 NOTIFY_SECRET_KEY),无法加解密 Webhook Secret");
        }
    }
}
