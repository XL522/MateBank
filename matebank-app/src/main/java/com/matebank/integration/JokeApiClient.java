package com.matebank.integration;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * JokeAPI 上游 HTTP 客户端。请求目标固定为官方 HTTPS 主机。
 */
public class JokeApiClient {
    private static final URI BASE_URI = URI.create("https://v2.jokeapi.dev/");
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);
    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    public Response fetch(String categories) throws IOException, InterruptedException {
        String path = "joke/" + categories
                + "?lang=en&amount=1"
                + "&blacklistFlags=nsfw,religious,racist,sexist,explicit";
        URI uri = BASE_URI.resolve(path);
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(REQUEST_TIMEOUT)
                .header("Accept", "application/json")
                .GET()
                .build();
        HttpResponse<String> response = CLIENT.send(
                request, HttpResponse.BodyHandlers.ofString());
        return new Response(response.statusCode(), response.body());
    }

    public record Response(int status, String body) {
    }
}
