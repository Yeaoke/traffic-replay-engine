package com.example.app.proxy;

import static org.junit.Assert.assertNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.example.app.dto.input.ProxyRequest;
import com.example.app.dto.output.ProxyResponse;
import com.example.app.recorder.TrafficRecord;
import com.example.app.recorder.TrafficRecorder;
import com.example.app.storage.InMemoryTrafficStorage;
import com.example.app.storage.TrafficStorage;
import com.example.app.upstream.UpstreamClient;

import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.http.DefaultFullHttpRequest;
import io.netty.handler.codec.http.DefaultHttpHeaders;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpVersion;
import io.netty.handler.timeout.ReadTimeoutException;
import io.netty.util.CharsetUtil;
import reactor.core.publisher.Mono;
import java.net.ConnectException;

@ExtendWith(MockitoExtension.class)
class ProxyHandlerTest {

    @Mock
    private UpstreamClient upstreamClient;

    private EmbeddedChannel channel;
    private TrafficStorage storage;
    private TrafficRecorder trafficRecorder;

    @BeforeEach
    void setUp() {
        storage = new InMemoryTrafficStorage(10);
        trafficRecorder = new TrafficRecorder(storage);

        channel = new EmbeddedChannel(
            new ProxyHandler(upstreamClient, trafficRecorder)
        );
    }

    @AfterEach
    void tearDown() {
        channel.finishAndReleaseAll();
    }

    @Test
    void checkProxyHandlerWork_StatusCreated() {
        ProxyResponse proxyResponse = new ProxyResponse(
            201,
            new DefaultHttpHeaders(),
            "OK"
        );

        ArgumentCaptor<ProxyRequest> captor =
            ArgumentCaptor.forClass(ProxyRequest.class);

        when(upstreamClient.forward(any(ProxyRequest.class)))
            .thenReturn(Mono.just(proxyResponse));

        var request = new DefaultFullHttpRequest(
            HttpVersion.HTTP_1_1,
            HttpMethod.POST,
            "/messages",
            Unpooled.copiedBuffer("Hello", CharsetUtil.UTF_8)
        );

        channel.writeInbound(request);

        verify(upstreamClient).forward(captor.capture());

        ProxyRequest captured = captor.getValue();

        assertEquals(HttpMethod.POST, captured.method());
        assertEquals("/messages", captured.uri());
        assertEquals("Hello", captured.body());

        FullHttpResponse response = channel.readOutbound();

        assertNotNull(response);

        try {
            assertEquals(HttpResponseStatus.CREATED, response.status());
            assertEquals("OK", response.content().toString(CharsetUtil.UTF_8));

            assertEquals(1, storage.size());

            TrafficRecord record = storage.findAll().getFirst();

            assertEquals(captured, record.proxyRequest());
            assertEquals(proxyResponse, record.proxyResponse());
            assertEquals(7, record.id().version());
            assertNotNull(record.timestamp());
            assertNotNull(record.duration());
            assertFalse(record.duration().isNegative());
            assertNull(record.errorMessage());

        } finally {
            response.release();
        }
    }

    @Test
    void shouldReturnBadGatewayWhenUpstreamUnavailable() {
        when(upstreamClient.forward(any(ProxyRequest.class)))
            .thenReturn(Mono.error(
                new ConnectException("Connection refused")
            ));

        var request = new DefaultFullHttpRequest(
            HttpVersion.HTTP_1_1,
            HttpMethod.GET,
            "/messages"
        );

        channel.writeInbound(request);

        FullHttpResponse response = channel.readOutbound();
        assertNotNull(response);

        try {
            assertEquals(HttpResponseStatus.BAD_GATEWAY, response.status());

            assertEquals(1, storage.size());

            TrafficRecord record = storage.findAll().getFirst();

            assertEquals(502, record.proxyResponse().status());
            assertEquals("/messages", record.proxyRequest().uri());
            assertNotNull(record.errorMessage());

        } finally {
            response.release();
        }
    }

    @Test
    void shouldReturnGatewayTimeoutWhenUpstreamTimesOut() {
        when(upstreamClient.forward(any(ProxyRequest.class)))
            .thenReturn(Mono.error(ReadTimeoutException.INSTANCE));

        var request = new DefaultFullHttpRequest(
            HttpVersion.HTTP_1_1,
            HttpMethod.GET,
            "/messages"
        );

        channel.writeInbound(request);

        FullHttpResponse response = channel.readOutbound();
        assertNotNull(response);

        try {
            assertEquals(HttpResponseStatus.GATEWAY_TIMEOUT, response.status());

            assertEquals(1, storage.size());

            TrafficRecord record = storage.findAll().getFirst();

            assertEquals(504, record.proxyResponse().status());
            assertEquals("/messages", record.proxyRequest().uri());
            assertNotNull(record.errorMessage());

        } finally {
            response.release();
        }
    }
}
