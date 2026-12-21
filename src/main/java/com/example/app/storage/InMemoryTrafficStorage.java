package com.example.app.storage;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.SequencedMap;
import java.util.UUID;

import com.example.app.recorder.TrafficRecord;

public class InMemoryTrafficStorage implements TrafficStorage {

    private final SequencedMap<UUID, TrafficRecord> queue = new LinkedHashMap<>();

    private final int capacity;

    public InMemoryTrafficStorage(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("Capacity must be greater than 0");
        }
        this.capacity = capacity;
    }

    @Override
    public synchronized void save(TrafficRecord record) {
        queue.put(record.id(), record);

        if (queue.size() > capacity) {
            queue.pollFirstEntry();
        }
    }

    @Override
    public synchronized Optional<TrafficRecord> findById(UUID id) {
        return Optional.ofNullable(queue.get(id));
    }

    @Override
    public synchronized List<TrafficRecord> findAll() {
        return List.copyOf(queue.values());
    }

    @Override
    public synchronized void clear() {
        queue.clear();
    }

    @Override
    public synchronized int size() {
        return queue.size();
    }
}
