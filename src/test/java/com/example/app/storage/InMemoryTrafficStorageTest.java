package com.example.app.storage;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.example.app.dto.input.ProxyRequest;
import com.example.app.dto.output.ProxyResponse;
import com.example.app.recorder.TrafficRecord;
import com.github.f4b6a3.uuid.UuidCreator;

import io.netty.handler.codec.http.DefaultHttpHeaders;
import io.netty.handler.codec.http.HttpMethod;

class InMemoryTrafficStorageTest {

    private TrafficStorage trafficStorage;

    @BeforeEach
    void setUp() {
        trafficStorage = new InMemoryTrafficStorage(3);
    }

    private TrafficRecord createRecord() {
        return new TrafficRecord(
            UuidCreator.getTimeOrderedEpoch(),
            Instant.now(),
            new ProxyRequest(
                HttpMethod.GET,
                "/messages",
                new DefaultHttpHeaders(),
                ""
            ),
            new ProxyResponse(
                200,
                new DefaultHttpHeaders(),
                "OK"
            ),
            Duration.ofSeconds(2),
            null
        );
    }

    @Test
    void shouldSaveTrafficRecord() {
        TrafficRecord record = createRecord();

        trafficStorage.save(record);

        assertEquals(1, trafficStorage.size());
        assertEquals(record, trafficStorage.findById(record.id()).orElseThrow());
    }

    @Test
    void shouldRemoveOldestRecordWhenCapacityExceeded() {
        TrafficRecord record1 = createRecord();
        TrafficRecord record2 = createRecord();
        TrafficRecord record3 = createRecord();
        TrafficRecord record4 = createRecord();

        trafficStorage.save(record1);
        trafficStorage.save(record2);
        trafficStorage.save(record3);

        assertEquals(List.of(record1, record2, record3), trafficStorage.findAll());

        trafficStorage.save(record4);

        assertTrue(trafficStorage.findById(record1.id()).isEmpty());
        assertEquals(List.of(record2, record3, record4), trafficStorage.findAll());
    }

    @Test
    void shouldUpdateExistingRecordWithoutEviction() {
        TrafficRecord record1 = createRecord();
        TrafficRecord record2 = createRecord();
        TrafficRecord record3 = createRecord();

        trafficStorage.save(record1);
        trafficStorage.save(record2);
        trafficStorage.save(record3);

        TrafficRecord record2Updated = new TrafficRecord(
            record2.id(),
            record2.timestamp(),
            record2.proxyRequest(),
            new ProxyResponse(
                201,
                new DefaultHttpHeaders(),
                "Updated"
            ),
            record2.duration(),
            record2.errorMessage()
        );

        trafficStorage.save(record2Updated);

        assertEquals(3, trafficStorage.size());

        assertEquals(
            record2Updated,
            trafficStorage.findById(record2.id()).orElseThrow()
        );

        assertEquals(
            List.of(record1, record2Updated, record3),
            trafficStorage.findAll()
        );
    }

    @Test
    void shouldClearStorage() {
        TrafficRecord record1 = createRecord();
        TrafficRecord record2 = createRecord();
        TrafficRecord record3 = createRecord();

        trafficStorage.save(record1);
        trafficStorage.save(record2);
        trafficStorage.save(record3);

        trafficStorage.clear();

        assertEquals(0, trafficStorage.size());
        assertTrue(trafficStorage.findAll().isEmpty());
        assertTrue(trafficStorage.findById(record1.id()).isEmpty());
        assertTrue(trafficStorage.findById(record2.id()).isEmpty());
        assertTrue(trafficStorage.findById(record3.id()).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -10, -100})
    void shouldRejectInvalidCapacity(int capacity) {
        assertThrows(
            IllegalArgumentException.class,
            () -> new InMemoryTrafficStorage(capacity)
        );
    }

    @Test
    void shouldReturnIndependentList() {
        TrafficRecord record1 = createRecord();
        TrafficRecord record2 = createRecord();
        TrafficRecord record3 = createRecord();

        trafficStorage.save(record1);
        trafficStorage.save(record2);
        trafficStorage.save(record3);

        List<TrafficRecord> copy = trafficStorage.findAll();

        trafficStorage.clear();

        assertEquals(0, trafficStorage.size());
        assertEquals(3, copy.size());
        assertEquals(List.of(record1, record2, record3), copy);
    }

    @Test
    void shouldReturnUnmodifiableList() {
        trafficStorage.save(createRecord());

        List<TrafficRecord> copy = trafficStorage.findAll();

        assertThrows(
            UnsupportedOperationException.class,
            () -> copy.add(createRecord())
        );
    }
}
