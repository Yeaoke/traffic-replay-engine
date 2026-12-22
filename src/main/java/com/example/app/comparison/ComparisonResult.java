package com.example.app.comparison;

import java.util.List;
import java.util.UUID;

public record ComparisonResult(
    UUID recordId,
    ComparisonStatus status,
    List<Difference> differences,
    String errorMessage
) {
    public ComparisonResult {
        differences = List.copyOf(differences);
    }
}