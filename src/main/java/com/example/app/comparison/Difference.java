package com.example.app.comparison;

public record Difference(
    DifferenceType type,
    String field,
    String expected,
    String actual
) {}
