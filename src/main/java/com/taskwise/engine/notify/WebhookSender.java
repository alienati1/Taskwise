package com.taskwise.engine.notify;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * WEBHOOK sender: POSTs the JSON body. When a secret is configured the body is signed with
 * HMAC-SHA256 in the {@value WebhookSigner#HEADER} header. Non-2xx responses are failures.
 * Redirects are not followed.
 */
@Component
public class WebhookSender implements NotificationSender {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    private final HttpClient client;

    @Autowired
    public WebhookSender() {
        this(HttpClient.newBuilder().connectTimeout(TIMEOUT).followRedirects(HttpClient.Redirect.NEVER).build());
    }

    WebhookSender(HttpClient client) {
        this.client = client;
    }

    @Override
    public String channelType() {
        return "WEBHOOK";
    }

    @Override
    public void send(NotifyMessage message) throws Exception {
        if (message.webhookUrl() == null || message.webhookUrl().isBlank()) {
            throw new IllegalStateException("webhook url missing");
        }
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(message.webhookUrl()))
                .timeout(TIMEOUT)
                .header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(message.body()));
        if (message.webhookSecret() != null && !message.webhookSecret().isEmpty()) {
            builder.header(WebhookSigner.HEADER, WebhookSigner.sign(message.webhookSecret(), message.body()));
        }
        HttpResponse<Void> response = client.send(builder.build(), HttpResponse.BodyHandlers.discarding());
        int code = response.statusCode();
        if (code < 200 || code >= 300) {
            throw new IllegalStateException("webhook responded HTTP " + code);
        }
    }
}
