package com.matebank.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Flow;

import org.junit.jupiter.api.Test;

class ImgflipClientTest {
    @Test
    void sendsBearerAndUtf8FormWithBothCaptionPositions() throws Exception {
        for (List<String> texts : List.of(
                List.of("上 &", "", "text0=%E4%B8%8A+%26&text1="),
                List.of("", "下+", "text0=&text1=%E4%B8%8B%2B"),
                List.of("top", "bottom", "text0=top&text1=bottom"))) {
            var request = ImgflipClient.captionRequest("test-only", "61579", texts.get(0), texts.get(1));
            assertEquals("POST", request.method());
            assertEquals("https://api.imgflip.com/caption_image", request.uri().toString());
            assertEquals("Bearer test-only", request.headers().firstValue("Authorization").orElseThrow());
            assertEquals("application/x-www-form-urlencoded",
                    request.headers().firstValue("Content-Type").orElseThrow());
            assertEquals("template_id=61579&" + texts.get(2), body(request.bodyPublisher().orElseThrow()));
        }
    }

    @Test
    void serializesEmptyBoxesByTheirOriginalIndex() throws Exception {
        for (String first : List.of("First", "")) {
            var request = ImgflipClient.captionRequest("test-only", "87743020", List.of(first, "", "Last +"));
            assertEquals("template_id=87743020&boxes%5B0%5D%5Btext%5D=" + first
                    + "&boxes%5B1%5D%5Btext%5D=&boxes%5B2%5D%5Btext%5D=Last+%2B",
                    body(request.bodyPublisher().orElseThrow()));
        }
    }

    @Test
    void allowsOnlyHttpsImgflipImageAddresses() throws Exception {
        ImgflipClient.validateImage(URI.create("https://i.imgflip.com/example.jpg"));
        for (String uri : List.of("http://i.imgflip.com/example.jpg", "https://imgflip.com/example.jpg",
                "https://i.imgflip.com:444/example.jpg", "https://i.imgflip.com/example.jpg#fragment")) {
            assertThrows(IOException.class, () -> ImgflipClient.validateImage(URI.create(uri)));
        }
    }

    private static String body(Flow.Publisher<ByteBuffer> publisher) throws Exception {
        var output = new ByteArrayOutputStream();
        var complete = new CompletableFuture<String>();
        publisher.subscribe(new Flow.Subscriber<>() {
            @Override
            public void onSubscribe(Flow.Subscription subscription) {
                subscription.request(Long.MAX_VALUE);
            }

            @Override
            public void onNext(ByteBuffer buffer) {
                byte[] bytes = new byte[buffer.remaining()];
                buffer.get(bytes);
                output.writeBytes(bytes);
            }

            @Override
            public void onError(Throwable exception) {
                complete.completeExceptionally(exception);
            }

            @Override
            public void onComplete() {
                complete.complete(output.toString(StandardCharsets.UTF_8));
            }
        });
        return complete.get();
    }
}
