package com.example.app.replay;

import static org.junit.Assert.assertNull;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.net.ConnectException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.example.app.dto.input.ProxyRequest;
import com.example.app.dto.output.ProxyResponse;
import com.example.app.recorder.TrafficRecord;
import com.example.app.storage.InMemoryTrafficStorage;
import com.example.app.storage.TrafficStorage;
import com.example.app.upstream.UpstreamClient;
import com.github.f4b6a3.uuid.UuidCreator;

import io.netty.handler.codec.http.DefaultHttpHeaders;
import io.netty.handler.codec.http.HttpMethod;
import reactor.core.publisher.Mono;

@ExtendWith(MockitoExtension.class)
class ReplayEngineTest {
    
    @Mock
    private UpstreamClient upstreamClient;

    private TrafficStorage trafficStorage;
    private ReplayEngine replayEngine;

    @BeforeEach
    void setUp() {
        trafficStorage = new InMemoryTrafficStorage(10);
        replayEngine = new ReplayEngine(trafficStorage, upstreamClient);
    }

    private TrafficRecord createRecord(String uri) {
        return new TrafficRecord(
            UuidCreator.getTimeOrderedEpoch(),
            Instant.now(),
            new ProxyRequest(
                HttpMethod.GET,
                uri,
                new DefaultHttpHeaders(),
                ""
            ),
            new ProxyResponse(
                200,
                new DefaultHttpHeaders(),
                "Original response"
            ),
            Duration.ofMillis(100),
            null
        );
    }

    @Test
    void shouldReplayRecordedRequest() {
        TrafficRecord record = createRecord("/messages");

        trafficStorage.save(record);

        ProxyResponse response = new ProxyResponse(
            201,
            new DefaultHttpHeaders(),
            "Replay response"
        );

        when(upstreamClient.forward(record.proxyRequest()))
            .thenReturn(Mono.just(response));

        ReplayResult result = replayEngine.replay(record.id())
            .block(Duration.ofSeconds(10));

        assertNotNull(result);

        assertEquals(record.id(), result.id());
        assertEquals(record.proxyResponse(), result.originalProxyResponse());
        assertEquals(response, result.replayProxyResponse());
        assertEquals(record.duration(), result.originalDuration());

        assertNotNull(result.replayDuration());
        assertFalse(result.replayDuration().isNegative());
        assertNull(result.errorMessage());

        verify(upstreamClient).forward(record.proxyRequest());
    }

    @Test
    void shouldFailWhenRecordNotFound() {
        UUID unknownId = UuidCreator.getTimeOrderedEpoch();

        assertThrows(
            IllegalArgumentException.class,
            () -> replayEngine.replay(unknownId)
                .block(Duration.ofSeconds(10))
        );

        verifyNoInteractions(upstreamClient);
    }

    @Test
    void shouldHandleUpstreamError() {
        TrafficRecord record = createRecord("/messages");

        trafficStorage.save(record);

        when(upstreamClient.forward(record.proxyRequest()))
            .thenReturn(Mono.error(
                new ConnectException("Connection refused")
            ));

        ReplayResult result = replayEngine.replay(record.id())
            .block(Duration.ofSeconds(10));

        assertNotNull(result);

        assertEquals(record.id(), result.id());
        assertEquals(record.proxyResponse(), result.originalProxyResponse());

        assertNull(result.replayProxyResponse());
        assertNotNull(result.errorMessage());
        assertTrue(result.errorMessage().contains("Connection refused"));

        assertNotNull(result.replayDuration());

        verify(upstreamClient).forward(record.proxyRequest());
    }

    @Test
    void shouldReplayAllInOrder() {
        TrafficRecord record1 = createRecord("/users");
        TrafficRecord record2 = createRecord("/messages");
        TrafficRecord record3 = createRecord("/products");

        trafficStorage.save(record1);
        trafficStorage.save(record2);
        trafficStorage.save(record3);

        when(upstreamClient.forward(any(ProxyRequest.class)))
            .thenReturn(Mono.just(
                new ProxyResponse(
                    200,
                    new DefaultHttpHeaders(),
                    "OK"
                )
            ));

        List<ReplayResult> results = replayEngine.replayAll()
            .collectList()
            .block(Duration.ofSeconds(10));

        assertNotNull(results);
        assertEquals(3, results.size());

        assertEquals(record1.id(), results.get(0).id());
        assertEquals(record2.id(), results.get(1).id());
        assertEquals(record3.id(), results.get(2).id());

        InOrder order = inOrder(upstreamClient);

        order.verify(upstreamClient).forward(record1.proxyRequest());
        order.verify(upstreamClient).forward(record2.proxyRequest());
        order.verify(upstreamClient).forward(record3.proxyRequest());

        verify(upstreamClient, times(3))
            .forward(any(ProxyRequest.class));
    }

    @Test
    void shouldContinueAfterFailedReplay() {
        TrafficRecord record1 = createRecord("/users");
        TrafficRecord record2 = createRecord("/messages");
        TrafficRecord record3 = createRecord("/products");

        trafficStorage.save(record1);
        trafficStorage.save(record2);
        trafficStorage.save(record3);

        when(upstreamClient.forward(record1.proxyRequest()))
            .thenReturn(Mono.just(
                new ProxyResponse(
                    200,
                    new DefaultHttpHeaders(),
                    "First"
                )
            ));

        when(upstreamClient.forward(record2.proxyRequest()))
            .thenReturn(Mono.error(
                new ConnectException("Connection refused")
            ));

        when(upstreamClient.forward(record3.proxyRequest()))
            .thenReturn(Mono.just(
                new ProxyResponse(
                    200,
                    new DefaultHttpHeaders(),
                    "Third"
                )
            ));

        List<ReplayResult> results = replayEngine.replayAll()
            .collectList()
            .block(Duration.ofSeconds(10));

        assertNotNull(results);
        assertEquals(3, results.size());

        assertEquals("First", results.get(0).replayProxyResponse().body());
        assertNull(results.get(0).errorMessage());

        assertNull(results.get(1).replayProxyResponse());
        assertNotNull(results.get(1).errorMessage());

        assertEquals("Third", results.get(2).replayProxyResponse().body());
        assertNull(results.get(2).errorMessage());

        verify(upstreamClient, times(3))
            .forward(any(ProxyRequest.class));
    }
}
