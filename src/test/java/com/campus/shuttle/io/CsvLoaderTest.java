package com.campus.shuttle.io;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.*;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CsvLoaderTest {

    @Test
    void validDataLoadsCleanly() throws Exception {
        assertDoesNotThrow(() -> CsvLoader.load(Path.of("data")));
    }

    @Test
    void corruptedDataIsRejectedWithRowNumbers(@TempDir Path tmp) throws Exception {
        for (String f : List.of("stops.csv", "trips.csv", "stop_times.csv", "transfers.csv", "footpaths.csv")) {
            Files.copy(Path.of("data", f), tmp.resolve(f));
        }
        Files.writeString(tmp.resolve("stop_times.csv"), "GATE1TRIP,999,NOWHERESTOP,08:00:00,08:00:00\n", StandardOpenOption.APPEND);
        Files.writeString(tmp.resolve("footpaths.csv"), "GATE1,LIBRARY,-50\n", StandardOpenOption.APPEND);
        Files.writeString(tmp.resolve("stops.csv"), "GATE1,Duplicate Gate,10.0,76.0\n", StandardOpenOption.APPEND);

        ValidationException ex = assertThrows(ValidationException.class, () -> CsvLoader.load(tmp));
        assertTrue(ex.errors().size() >= 3);
        assertTrue(ex.errors().stream().anyMatch(e -> e.contains("row")));
    }

    @Test
    void timeParsingHandlesPastMidnight() {
        assertEquals(24L * 3600 + 15 * 60, CsvLoader.parseTime("24:15:00"));
        assertEquals("24:15:00", CsvLoader.formatTime(24L * 3600 + 15 * 60));
    }
}
