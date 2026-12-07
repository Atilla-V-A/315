package com.example.demo.hosting;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Keeps the free Render web service awake. Render puts a free service to sleep after
 * 15 minutes without incoming requests, and the next visitor then waits for a cold start.
 * This sends a small HEAD request to the service's own public URL at a regular interval
 * (default 10 minutes). The request goes through Render's proxy, so Render counts it as
 * incoming traffic.
 * Only runs when tracking.self-ping.url is set. On Render it comes from RENDER_EXTERNAL_URL,
 * which Render sets automatically, so it stays off locally.
 */
@Component
@ConditionalOnExpression("!'${tracking.self-ping.url:}'.isBlank()")
public class RenderKeepAlive {

    private static final Logger log = LoggerFactory.getLogger(RenderKeepAlive.class);

    private final HttpClient client;
    private final URI target;

    public RenderKeepAlive(@Value("${tracking.self-ping.url}") String url) {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build(), url);
    }

    RenderKeepAlive(HttpClient client, String url) {
        this.client = client;
        this.target = URI.create(url.endsWith("/") ? url : url + "/");
    }

    URI target() {
        return target;
    }

    // Runs repeatedly: first after 1 min, then every interval (default 10 min, under Render's 15 min limit)
    @Scheduled(initialDelayString = "${tracking.self-ping.initial-delay-ms:60000}",
            fixedDelayString = "${tracking.self-ping.interval-ms:600000}")
    public void ping() {
        HttpRequest request = HttpRequest.newBuilder(target)
                .method("HEAD", HttpRequest.BodyPublishers.noBody())
                .timeout(Duration.ofSeconds(20))
                .build();
        client.sendAsync(request, HttpResponse.BodyHandlers.discarding())
                .whenComplete((response, error) -> {
                    if (error != null) {
                        log.warn("Self-ping to {} failed: {}", target, error.getMessage());
                    } else {
                        log.debug("Self-ping to {} returned {}", target, response.statusCode());
                    }
                });
    }
}
