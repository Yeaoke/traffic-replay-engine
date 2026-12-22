package com.example.app.storage;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.example.app.recorder.TrafficRecord;

public interface TrafficStorage {
    void save(TrafficRecord record);

    Optional<TrafficRecord> findById(UUID id);

    List<TrafficRecord> findAll();

    void clear();

    int size();
}
