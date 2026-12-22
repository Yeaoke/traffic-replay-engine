package com.example.app.console;

import java.util.Locale;
import java.util.Scanner;
import java.util.UUID;

import com.example.app.comparison.ComparisonResult;
import com.example.app.comparison.ResponseComparator;
import com.example.app.replay.ReplayEngine;
import com.example.app.storage.TrafficStorage;

import lombok.extern.log4j.Log4j2;

@Log4j2
public class ConsoleHandler {

    private final TrafficStorage storage;
    private final ReplayEngine replayEngine;
    private final ResponseComparator comparator;

    public ConsoleHandler(
        TrafficStorage storage,
        ReplayEngine replayEngine,
        ResponseComparator comparator
    ) {
        this.storage = storage;
        this.replayEngine = replayEngine;
        this.comparator = comparator;
    }

    public void run() {
        showHelp();

        try (Scanner scanner = new Scanner(System.in)) {
            while (scanner.hasNextLine()) {
                String command = scanner.nextLine().trim();

                if (command.equalsIgnoreCase("exit")) {
                    break;
                }

                execute(command);
            }
        }
    }

    private void execute(String command) {
        if (command.isBlank()) {
            return;
        }

        String[] parts = command.split("\\s+", 2);

        switch (parts[0].toLowerCase(Locale.ROOT)) {
            case "list" -> showRecords();

            case "size" -> log.info(
                "Количество записей: {}", storage.size()
            );

            case "clear" -> {
                storage.clear();
                log.info("Хранилище очищено");
            }

            case "replay" -> {
                if (parts.length < 2) {
                    log.warn("Использование: replay <uuid>");
                    return;
                }

                replayRecord(parts[1]);
            }

            case "replay-all" -> replayAll();

            case "help" -> showHelp();

            default -> log.warn("Неизвестная команда: {}", command);
        }
    }

    private void showRecords() {
        var records = storage.findAll();

        if (records.isEmpty()) {
            log.info("Хранилище пустое");
            return;
        }

        records.forEach(record -> log.info(
            "ID: {} | {} {} | Status: {} | Duration: {} ms",
            record.id(),
            record.proxyRequest().method(),
            record.proxyRequest().uri(),
            record.proxyResponse().status(),
            record.duration().toMillis()
        ));
    }

    private void replayRecord(String value) {
        try {
            UUID id = UUID.fromString(value);

            replayEngine.replay(id)
                .map(comparator::compare)
                .subscribe(
                    this::printResult,
                    error -> log.error(
                        "Ошибка воспроизведения", error
                    )
                );

        } catch (IllegalArgumentException e) {
            log.warn("Некорректный UUID: {}", value);
        }
    }

    private void replayAll() {
        replayEngine.replayAll()
            .map(comparator::compare)
            .subscribe(
                this::printResult,
                error -> log.error(
                    "Ошибка массового воспроизведения", error
                ),
                () -> log.info("Воспроизведение завершено")
            );
    }

    private void showHelp() {
        log.info("""
            Доступные команды:
            list           - показать записи
            size           - количество записей
            clear          - очистить хранилище
            replay <uuid>  - воспроизвести запрос
            replay-all     - воспроизвести все запросы
            help           - показать справку
            exit           - завершить работу
            """);
    }

    private void printResult(ComparisonResult result) {
        log.info(
            "Record ID: {} | Status: {}",
            result.recordId(),
            result.status()
        );

        result.differences().forEach(difference ->
            log.info(
                "Type: {} | Field: {} | Expected: {} | Actual: {}",
                difference.type(),
                difference.field(),
                difference.expected(),
                difference.actual()
            )
        );

        if (result.errorMessage() != null) {
            log.warn("Ошибка: {}", result.errorMessage());
        }
    }
}
