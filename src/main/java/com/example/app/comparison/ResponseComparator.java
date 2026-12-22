package com.example.app.comparison;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.example.app.dto.output.ProxyResponse;
import com.example.app.replay.ReplayResult;

public class ResponseComparator {

    public ComparisonResult compare(ReplayResult result) {
        ProxyResponse original = result.originalProxyResponse();
        ProxyResponse replay = result.replayProxyResponse();

        if (result.errorMessage() != null || original == null || replay == null) {

            return new ComparisonResult(
                result.id(),
                ComparisonStatus.ERROR,
                List.of(),
                Objects.requireNonNullElse(
                    result.errorMessage(),
                    "Response is missing"
                )
            );
        }

        List<Difference> differences = new ArrayList<>();

        compareStatus(original, replay, differences);
        compareBody(original, replay, differences);

        ComparisonStatus status = differences.isEmpty() ? ComparisonStatus.MATCH : ComparisonStatus.DIFFERENT;

        return new ComparisonResult(
            result.id(),
            status,
            differences,
            null
        );
    }

    private void compareStatus(
        ProxyResponse original,
        ProxyResponse replay,
        List<Difference> differences
    ) {
        if (original.status() != replay.status()) {
            differences.add(new Difference(
                    DifferenceType.STATUS,
                    "status",
                    String.valueOf(original.status()),
                    String.valueOf(replay.status())
                )
            );
        }
    }

    private void compareBody(
        ProxyResponse original,
        ProxyResponse replay,
        List<Difference> differences
    ) {
        if (!Objects.equals(original.body(), replay.body())) {
            differences.add(
                new Difference(
                    DifferenceType.BODY,
                    "body",
                    original.body(),
                    replay.body()
                )
            );
        }
    }
}
