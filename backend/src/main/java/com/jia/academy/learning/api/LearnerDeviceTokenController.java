package com.jia.academy.learning.api;

import com.jia.academy.security.CurrentUser;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Authenticated, owner-scoped push-token lifecycle.
 *
 * The raw provider token is never returned to the client or written to logs.
 * A one-way digest is used as the cross-account uniqueness key so an app
 * reinstall/account switch reassigns the token instead of leaving two owners.
 */
@RestController
@RequestMapping("/api/v1/me/device-tokens")
public class LearnerDeviceTokenController {
    private final JdbcTemplate jdbc;

    public LearnerDeviceTokenController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostMapping
    public Map<String, Object> register(@AuthenticationPrincipal CurrentUser user,
                                        @RequestBody DeviceTokenRequest request) {
        requireUser(user);
        validate(request);
        String hash = sha256(request.token());
        UUID id = jdbc.queryForObject("""
            INSERT INTO learner_device_push_tokens
                (id, user_id, platform, token_hash, token_value, active, last_seen_at, created_at, updated_at)
            VALUES (?, ?, ?, ?, ?, true, ?, ?, ?)
            ON CONFLICT (token_hash) DO UPDATE SET
                user_id = EXCLUDED.user_id,
                platform = EXCLUDED.platform,
                token_value = EXCLUDED.token_value,
                active = true,
                last_seen_at = EXCLUDED.last_seen_at,
                updated_at = EXCLUDED.updated_at
            RETURNING id
            """, UUID.class, UUID.randomUUID(), user.id(), request.platform().trim().toUpperCase(),
            hash, request.token().trim(), Timestamp.from(Instant.now()),
            Timestamp.from(Instant.now()), Timestamp.from(Instant.now()));
        return Map.of("id", id.toString(), "platform", request.platform().trim().toUpperCase(),
            "active", true);
    }

    /** Revoke one token only when it belongs to the authenticated learner. */
    @DeleteMapping("/{tokenId}")
    public Map<String, Object> revoke(@AuthenticationPrincipal CurrentUser user,
                                      @PathVariable UUID tokenId) {
        requireUser(user);
        int changed = jdbc.update("""
            UPDATE learner_device_push_tokens
            SET active = false, updated_at = CURRENT_TIMESTAMP
            WHERE id = ? AND user_id = ? AND active = true
            """, tokenId, user.id());
        return Map.of("revoked", changed == 1);
    }

    /** Logout/account removal path: disable every active token owned by this learner. */
    @DeleteMapping
    public Map<String, Object> revokeAll(@AuthenticationPrincipal CurrentUser user) {
        requireUser(user);
        int changed = jdbc.update("""
            UPDATE learner_device_push_tokens
            SET active = false, updated_at = CURRENT_TIMESTAMP
            WHERE user_id = ? AND active = true
            """, user.id());
        return Map.of("revokedCount", changed);
    }

    static void validate(DeviceTokenRequest request) {
        if (request == null || request.platform() == null || request.token() == null) {
            badRequest("platform and token are required");
        }
        String platform = request.platform().trim().toUpperCase();
        if (!platform.equals("ANDROID") && !platform.equals("IOS")) {
            badRequest("platform must be ANDROID or IOS");
        }
        String token = request.token().trim();
        if (token.length() < 20 || token.length() > 4096
                || token.chars().anyMatch(Character::isWhitespace)) {
            badRequest("token must contain 20–4096 non-whitespace characters");
        }
    }

    static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(value.trim().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }

    private static void requireUser(CurrentUser user) {
        if (user == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unauthenticated");
    }

    private static void badRequest(String message) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    public record DeviceTokenRequest(String platform, String token) {}
}
