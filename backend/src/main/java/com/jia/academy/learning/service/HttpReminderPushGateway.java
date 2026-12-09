package com.jia.academy.learning.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * HTTPS adapter for a configured push-provider gateway. The provider must honor
 * Idempotency-Key to prevent duplicate delivery after a worker crash/retry.
 */
@Component
@ConditionalOnProperty(name = "jia.push.enabled", havingValue = "true")
public class HttpReminderPushGateway implements ReminderPushGateway {
    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5)).build();
    private final ObjectMapper mapper;
    private final URI endpoint;
    private final String bearerToken;

    public HttpReminderPushGateway(ObjectMapper mapper,
            @Value("${jia.push.endpoint:}") String endpoint,
            @Value("${jia.push.token:}") String bearerToken) {
        this.mapper = mapper;
        this.endpoint = URI.create(endpoint == null ? "" : endpoint.trim());
        this.bearerToken = bearerToken == null ? "" : bearerToken.trim();
        if (!"https".equalsIgnoreCase(this.endpoint.getScheme()) || this.endpoint.getHost() == null
                || this.bearerToken.isBlank()) {
            throw new IllegalStateException("Push delivery requires an HTTPS endpoint and configured bearer token");
        }
    }

    @Override
    public DeliveryResult send(PushMessage message) {
        try {
            String json = mapper.writeValueAsString(Map.of(
                    "token", message.token(), "platform", message.platform(),
                    "title", message.title(), "body", message.body(),
                    "deepLink", message.deepLink()));
            HttpRequest request = HttpRequest.newBuilder(endpoint)
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Bearer " + bearerToken)
                    .header("Idempotency-Key", message.idempotencyKey())
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            if (status >= 200 && status < 300) {
                String messageId = null;
                try { messageId = mapper.readTree(response.body()).path("messageId").asText(null); }
                catch (Exception ignored) { /* Provider response IDs are optional. */ }
                return new DeliveryResult(true, false, false, messageId, null);
            }
            boolean invalidToken = status == 404 || status == 410;
            boolean retryable = status == 408 || status == 425 || status == 429 || status >= 500;
            return new DeliveryResult(false, retryable, invalidToken, null, "PROVIDER_HTTP_" + status);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return new DeliveryResult(false, true, false, null, "PROVIDER_INTERRUPTED");
        } catch (Exception failure) {
            return new DeliveryResult(false, true, false, null, "PROVIDER_UNAVAILABLE");
        }
    }
}
