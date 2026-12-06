package com.matebank.integration;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Flow;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import javax.net.ssl.SSLSession;

import org.junit.jupiter.api.Test;

class UnsplashDownloadClientTest {
    private static final URI MEDIA = URI.create("https://images.unsplash.com/photo?ixid=original");
    private static final URI TRACKING = URI.create("https://api.unsplash.com/photos/abc/download?ixid=one%2Ftwo&x=%2B");

    @Test
    void sendsTrackingUnchangedAndNeverSendsCredentialsToCdn() throws Exception {
        var calls = new AtomicInteger();
        var client = new UnsplashClient((request, handler) -> {
            int call = calls.getAndIncrement();
            if (call < 2) {
                assertEquals("Client-ID demo", request.headers().firstValue("Authorization").orElseThrow());
                assertEquals("v1", request.headers().firstValue("Accept-Version").orElseThrow());
                assertEquals(call == 0 ? "https://api.unsplash.com/photos/abc" : TRACKING.toString(), request.uri().toString());
                return reply(request, handler, 200, Map.of(), new byte[0], new AtomicBoolean());
            }
            assertTrue(request.headers().firstValue("Authorization").isEmpty());
            if (call == 2) {
                assertEquals(MEDIA, request.uri());
                return reply(request, handler, 302, Map.of("Location", List.of("//plus.unsplash.com/next")),
                        new byte[0], new AtomicBoolean());
            }
            assertEquals(URI.create("https://plus.unsplash.com/next"), request.uri());
            return reply(request, handler, 200, Map.of("Content-Type", List.of("image/webp")),
                    new byte[]{1, 2, 3}, new AtomicBoolean());
        });
        client.validateDownloadLocations("abc", TRACKING, MEDIA);
        assertEquals(200, client.photo("demo", "abc").status());
        assertEquals(200, client.trackDownload("demo", TRACKING));
        var image = client.downloadImage(MEDIA);
        assertEquals("image/webp", image.mime());
        assertArrayEquals(new byte[]{1, 2, 3}, image.body());
        assertEquals(4, calls.get());
    }

    @Test
    void rejectsUnsafeAddressesBeforeAnyConnectionToThem() {
        var calls = new AtomicInteger();
        var client = new UnsplashClient((request, handler) -> {
            calls.incrementAndGet();
            return reply(request, handler, 302, Map.of("Location", List.of("https://outside.invalid/file")),
                    new byte[0], new AtomicBoolean());
        });
        for (String address : List.of("http://images.unsplash.com/file", "https://images.unsplash.com:8443/file",
                "https://images.unsplash.com@outside.invalid/file", "https://images.unsplash.com.outside.invalid/file")) {
            assertThrows(IOException.class, () -> client.downloadImage(URI.create(address)));
        }
        assertThrows(IOException.class, () -> client.validateDownloadLocations("abc", MEDIA, MEDIA));
        assertThrows(IOException.class, () -> client.validateDownloadLocations("other", TRACKING, MEDIA));
        assertEquals(0, calls.get());
        assertThrows(IOException.class, () -> client.downloadImage(MEDIA));
        assertEquals(1, calls.get());
    }

    @Test
    void capsRedirectsAndRejectsUnexpectedMediaType() {
        var calls = new AtomicInteger();
        var redirect = new UnsplashClient((request, handler) -> {
            calls.incrementAndGet();
            return reply(request, handler, 302, Map.of("Location", List.of("/loop")),
                    new byte[0], new AtomicBoolean());
        });
        assertThrows(IOException.class, () -> redirect.downloadImage(MEDIA));
        assertEquals(4, calls.get());
        var html = new UnsplashClient((request, handler) -> reply(request, handler, 200,
                Map.of("Content-Type", List.of("text/html")), new byte[]{1}, new AtomicBoolean()));
        assertThrows(IOException.class, () -> html.downloadImage(MEDIA));
    }

    @Test
    void limitsDeclaredAndReceivedSize() {
        var oversized = new byte[UnsplashClient.MAX_IMAGE_BYTES + 1];
        var png = List.of("image/png");
        var cancelled = new AtomicBoolean();
        var declared = new UnsplashClient((request, handler) -> reply(request, handler, 200,
                Map.of("Content-Type", png, "Content-Length", List.of(Integer.toString(oversized.length))),
                new byte[0], new AtomicBoolean()));
        var chunked = new UnsplashClient((request, handler) -> reply(request, handler, 200,
                Map.of("Content-Type", png), oversized, cancelled));
        assertThrows(IOException.class, () -> declared.downloadImage(MEDIA));
        assertThrows(IOException.class, () -> chunked.downloadImage(MEDIA));
        assertTrue(cancelled.get());
    }

    @Test
    void preservesImageTimeout() {
        var client = new UnsplashClient((request, handler) ->
                CompletableFuture.failedFuture(new HttpTimeoutException("simulated")));
        assertThrows(HttpTimeoutException.class, () -> client.downloadImage(MEDIA));
    }

    private static CompletableFuture<HttpResponse<byte[]>> reply(HttpRequest request,
            HttpResponse.BodyHandler<byte[]> handler, int status, Map<String, List<String>> values,
            byte[] bytes, AtomicBoolean cancelled) {
        HttpHeaders headers = HttpHeaders.of(values, (name, value) -> true);
        try {
            var subscriber = handler.apply(new HttpResponse.ResponseInfo() {
                public int statusCode() { return status; }
                public HttpHeaders headers() { return headers; }
                public HttpClient.Version version() { return HttpClient.Version.HTTP_1_1; }
            });
            subscriber.onSubscribe(new Flow.Subscription() {
                public void request(long count) {}
                public void cancel() { cancelled.set(true); }
            });
            if (!cancelled.get() && bytes.length != 0) {
                subscriber.onNext(List.of(ByteBuffer.wrap(bytes)));
            }
            if (!cancelled.get()) {
                subscriber.onComplete();
            }
            return subscriber.getBody().<HttpResponse<byte[]>>thenApply(body -> new Reply(request, status, headers, body)).toCompletableFuture();
        } catch (RuntimeException exception) {
            return CompletableFuture.failedFuture(exception);
        }
    }

    private record Reply(HttpRequest request, int statusCode, HttpHeaders headers, byte[] body)
            implements HttpResponse<byte[]> {
        public Optional<HttpResponse<byte[]>> previousResponse() { return Optional.empty(); }
        public Optional<SSLSession> sslSession() { return Optional.empty(); }
        public URI uri() { return request.uri(); }
        public HttpClient.Version version() { return HttpClient.Version.HTTP_1_1; }
    }
}

