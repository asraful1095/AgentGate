package com.agentgate.agentgate.gateway.invoke;

import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;

/**
 * One RestClient per timeout value, built from Spring's instrumented
 * builder so every downstream request carries the W3C trace context and is
 * measured by Micrometer (C4). The read timeout is the per-tool timeout (FR10).
 */
@Component
public class HttpClients {

    private final RestClient.Builder builder;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(2))
            .version(HttpClient.Version.HTTP_1_1)
            .build();
    private final ConcurrentHashMap<Integer, RestClient> clients = new ConcurrentHashMap<>();

    public HttpClients(RestClient.Builder builder) {
        this.builder = builder;
    }

    public RestClient forTimeout(int timeoutMs) {
        return clients.computeIfAbsent(timeoutMs, ms -> {
            JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
            factory.setReadTimeout(Duration.ofMillis(ms));
            return builder.clone().requestFactory(factory).build();
        });
    }
}
