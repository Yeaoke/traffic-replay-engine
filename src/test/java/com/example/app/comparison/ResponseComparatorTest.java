package com.example.app.comparison;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.app.dto.output.ProxyResponse;
import com.example.app.replay.ReplayResult;
import com.github.f4b6a3.uuid.UuidCreator;

import io.netty.handler.codec.http.DefaultHttpHeaders;

class ResponseComparatorTest {

    private final ResponseComparator comparator = new ResponseComparator();
    private final UUID id = UuidCreator.getTimeOrderedEpoch();

    private ProxyResponse response(
        int status,
        String body
    ) {
        return new ProxyResponse(
            status,
            new DefaultHttpHeaders(),
            body
        );
    }

    private ComparisonResult compare(
        ProxyResponse original,
        ProxyResponse replay,
        String error
    ) {
        var input = new ReplayResult(
            id,
            original,
            replay,
            Duration.ofMillis(100),
            Duration.ofMillis(100),
            error
        );
        return comparator.compare(input);
    }

    @Test
    void shouldReturnMatchWhenResponsesEqual() {
        var result = compare(response(200, "Привет"), response(200, "Привет"), null);

        assertEquals(id, result.recordId());
        assertEquals(ComparisonStatus.MATCH, result.status());
        assertTrue(result.differences().isEmpty());
        assertNull(result.errorMessage());
    }

    @Test
    void shouldMatchEmptyBodiesForNoContent() {
        var result = compare(response(204, ""), response(204, ""), null);

        assertEquals(ComparisonStatus.MATCH, result.status());
        assertTrue(result.differences().isEmpty());
        assertNull(result.errorMessage());
    }

    @Test
    void shouldDetectStatusDifference() {
        var result = compare(response(200, "OK"), response(201, "OK"), null);

        assertEquals(ComparisonStatus.DIFFERENT, result.status());
        assertEquals(List.of(new Difference(DifferenceType.STATUS, "status", "200", "201")),
            result.differences());
        assertNull(result.errorMessage());
    }

    @Test
    void shouldDetectBodyDifference() {
        var result = compare(response(200, "Before"), response(200, "After"), null);

        assertEquals(ComparisonStatus.DIFFERENT, result.status());
        assertEquals(List.of(new Difference(DifferenceType.BODY, "body", "Before", "After")),
            result.differences());
        assertNull(result.errorMessage());
    }
}