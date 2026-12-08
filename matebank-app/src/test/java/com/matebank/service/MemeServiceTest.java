package com.matebank.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.net.URI;
import java.net.http.HttpTimeoutException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import com.matebank.integration.ImgflipClient;
import com.matebank.service.MemeService.MemeException;
import org.junit.jupiter.api.Test;

class MemeServiceTest {
    @Test
    void validatesInputBeforeCheckingCredentials() {
        var service = new MemeService(new ImgflipClient(), () -> null, Clock.systemUTC());
        assertEquals("INVALID_INPUT",
                assertThrows(MemeException.class, () -> service.generate(null, "hello", "")).code());
        assertEquals("INVALID_INPUT",
                assertThrows(MemeException.class, () -> service.generate("x", "hello", "")).code());
        assertEquals("INVALID_INPUT",
                assertThrows(MemeException.class, () -> service.generate("61579", " \t\u3000", "\u00a0\uFEFF")).code());
        assertEquals("MODULE_UNAVAILABLE",
                assertThrows(MemeException.class, () -> service.generate("61579", "", "bottom")).code());
        assertEquals("INVALID_INPUT",
                assertThrows(MemeException.class, () -> service.download("https://i.imgflip.com/example.jpg")).code());
    }

    @Test
    void referenceBindsToOneImageAndExpiresAtItsDeadline() throws Exception {
        var clock = new TestClock();
        var refs = new MemeDownloadRef(clock);
        var first = URI.create("https://i.imgflip.com/first.jpg");
        var second = URI.create("https://i.imgflip.com/second.jpg");
        String firstRef = refs.sign(first);
        String secondRef = refs.sign(second);
        assertEquals(first, refs.resolve(firstRef));
        assertEquals(second, refs.resolve(secondRef));

        String tampered = firstRef.substring(0, firstRef.indexOf('.')) + secondRef.substring(secondRef.indexOf('.'));
        assertThrows(IllegalArgumentException.class, () -> refs.resolve(tampered));
        clock.now = clock.now.plus(MemeDownloadRef.LIFETIME).minusSeconds(1);
        assertEquals(first, refs.resolve(firstRef));
        clock.now = clock.now.plusSeconds(1);
        assertThrows(MemeDownloadRef.ExpiredException.class, () -> refs.resolve(firstRef));
    }

    @Test
    void mapsOrderedTemplatesAndPreservesEmptyLists() throws Exception {
        var client = new FakeImgflip();
        var service = new MemeService(client, () -> null, Clock.systemUTC());
        client.templates = new ImgflipClient.Response(200, """
                {"success":true,"data":{"memes":[
                  {"id":"3","name":"First","url":"https://i.imgflip.com/3.jpg","box_count":3},
                  {"id":"1","name":"Second","url":"https://i.imgflip.com/1.jpg","box_count":2}
                ]}}
                """);
        assertEquals(new MemeService.TemplateList(List.of(
                new MemeService.Template("3", "First", "https://i.imgflip.com/3.jpg", 3),
                new MemeService.Template("1", "Second", "https://i.imgflip.com/1.jpg", 2)), false), service.templates());
        client.templates = new ImgflipClient.Response(200, """
                {"success":true,"data":{"memes":[]}}
                """);
        assertEquals(new MemeService.TemplateList(List.of(), false), service.templates());
    }

    @Test
    void preservesCaptionIndexesAndRetainsTheDoubleBoxProtocol() throws Exception {
        var client = new FakeImgflip();
        client.templates = new ImgflipClient.Response(200, """
                {"success":true,"data":{"memes":[
                  {"id":"3","name":"Three","url":"https://i.imgflip.com/3.jpg","box_count":3},
                  {"id":"2","name":"Two","url":"https://i.imgflip.com/2.jpg","box_count":2}
                ]}}
                """);
        client.caption = new ImgflipClient.Response(200, """
                {"success":true,"data":{"url":"https://i.imgflip.com/result.png"}}
                """);
        var service = new MemeService(client, () -> "test-key", Clock.systemUTC());
        service.generate("3", List.of("First", " \u3000", "Last"));
        assertEquals(List.of("First", "", "Last"), client.latestBoxes);
        service.generate("3", List.of("", "", "Last"));
        assertEquals(List.of("", "", "Last"), client.latestBoxes);
        assertEquals(400, assertThrows(MemeException.class,
                () -> service.generate("3", List.of("First", "Last"))).status());
        assertEquals(400, assertThrows(MemeException.class,
                () -> service.generate("3", List.of("", " \u3000", ""))).status());
        service.generate("2", List.of("", "Bottom"));
        assertEquals(List.of("test-key", "2", "", "Bottom"), client.latestCaption);
        service.generate("2", "Top", "");
        assertEquals(List.of("test-key", "2", "Top", ""), client.latestCaption);
    }

    @Test
    void signsGeneratedImageAndMapsUpstreamFailuresAndExpiry() throws Exception {
        var client = new FakeImgflip();
        var clock = new TestClock();
        var service = new MemeService(client, () -> " test-key ", clock);
        client.caption = new ImgflipClient.Response(200, """
                {"success":true,"data":{"url":"https://i.imgflip.com/current.png"}}
                """);
        var created = service.generate("4", "\u3000", "最后一句");
        assertEquals(List.of("test-key", "4", "", "最后一句"), client.latestCaption);
        assertEquals("https://i.imgflip.com/current.png", created.imageUrl());
        var downloaded = service.download(created.ref());
        assertEquals(URI.create(created.imageUrl()), client.downloadUri);
        assertEquals("matebank-meme.png", downloaded.filename());
        assertEquals("image/png", downloaded.mime());
        assertArrayEquals(FakeImgflip.PNG, downloaded.bytes());

        client.caption = new ImgflipClient.Response(200, """
                {"success":false,"error_message":"upstream details"}
                """);
        assertEquals("UPSTREAM_ERROR",
                assertThrows(MemeException.class, () -> service.generate("4", "", "again")).code());
        client.templates = new ImgflipClient.Response(429, "");
        assertEquals("UPSTREAM_RATE_LIMIT", assertThrows(MemeException.class, service::templates).code());
        client.timeout = true;
        assertEquals("UPSTREAM_TIMEOUT", assertThrows(MemeException.class, service::templates).code());
        clock.now = clock.now.plus(MemeDownloadRef.LIFETIME);
        var expired = assertThrows(MemeException.class, () -> service.download(created.ref()));
        assertEquals(404, expired.status());
        assertEquals("MEME_DOWNLOAD_EXPIRED", expired.code());
    }

    private static final class FakeImgflip extends ImgflipClient {
        private static final byte[] PNG = {(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a};
        private Response templates;
        private Response caption;
        private List<String> latestCaption;
        private List<String> latestBoxes;
        private URI downloadUri;
        private boolean timeout;

        @Override
        public Response templates() throws HttpTimeoutException {
            if (timeout) {
                throw new HttpTimeoutException("simulated");
            }
            return templates;
        }

        @Override
        public Response caption(String key, String id, String top, String bottom) {
            latestCaption = List.of(key, id, top, bottom);
            return caption;
        }

        @Override
        public Response caption(String key, String id, List<String> texts) {
            latestBoxes = texts;
            return caption;
        }

        @Override
        public Image download(URI uri) {
            downloadUri = uri;
            return new Image(200, "image/png", PNG);
        }
    }

    private static final class TestClock extends Clock {
        private Instant now = Instant.parse("2026-12-02T10:00:00Z");

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(now, zone);
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
