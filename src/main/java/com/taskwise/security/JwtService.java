package com.taskwise.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * HS256 JWT 签发与校验。不依赖 Spring。密钥由调用方从环境/配置传入,不在代码中硬编码。
 * sub 为数字用户 ID。校验失败一律返回 empty。
 */
public class JwtService {
    private static final int MIN_SECRET_BYTES = 32;
    private static final String HMAC = "HmacSHA256";
    private static final Base64.Encoder ENC = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DEC = Base64.getUrlDecoder();

    private final byte[] secret;
    private final Duration ttl;
    private final Clock clock;
    private final ObjectMapper mapper = new ObjectMapper();

    public JwtService(byte[] secret, Duration ttl, Clock clock) {
        if (secret == null || secret.length < MIN_SECRET_BYTES) {
            throw new IllegalArgumentException("JWT secret must be at least " + MIN_SECRET_BYTES + " bytes");
        }
        if (ttl == null || ttl.isZero() || ttl.isNegative()) {
            throw new IllegalArgumentException("JWT ttl must be positive");
        }
        this.secret = secret.clone();
        this.ttl = ttl;
        this.clock = clock;
    }

    public Duration ttl() {
        return ttl;
    }

    public String issue(long userId) {
        long now = clock.instant().getEpochSecond();
        ObjectNode header = mapper.createObjectNode();
        header.put("alg", "HS256");
        header.put("typ", "JWT");
        ObjectNode claims = mapper.createObjectNode();
        claims.put("sub", Long.toString(userId));
        claims.put("iat", now);
        claims.put("exp", now + ttl.getSeconds());
        String signingInput = b64(header.toString()) + "." + b64(claims.toString());
        return signingInput + "." + ENC.encodeToString(sign(signingInput));
    }

    /** 返回已验证令牌中的用户 ID;签名错误、算法不符、过期、格式非法均返回 empty。 */
    public Optional<Long> parseUserId(String token) {
        if (token == null) {
            return Optional.empty();
        }
        String[] parts = token.split("\\.", -1);
        if (parts.length != 3) {
            return Optional.empty();
        }
        try {
            byte[] given = DEC.decode(parts[2]);
            byte[] expected = sign(parts[0] + "." + parts[1]);
            if (!MessageDigest.isEqual(given, expected)) {
                return Optional.empty();
            }
            JsonNode header = mapper.readTree(DEC.decode(parts[0]));
            if (!"HS256".equals(header.path("alg").asText())) {
                return Optional.empty();
            }
            JsonNode claims = mapper.readTree(DEC.decode(parts[1]));
            if (!claims.path("exp").isIntegralNumber()
                    || claims.path("exp").asLong() <= clock.instant().getEpochSecond()) {
                return Optional.empty();
            }
            return Optional.of(Long.parseLong(claims.path("sub").asText()));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    private static String b64(String json) {
        return ENC.encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }

    private byte[] sign(String input) {
        try {
            Mac mac = Mac.getInstance(HMAC);
            mac.init(new SecretKeySpec(secret, HMAC));
            return mac.doFinal(input.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
