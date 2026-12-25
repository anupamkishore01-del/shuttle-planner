package com.campus.shuttle.io;

import com.campus.shuttle.model.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

/**
 * Loads and validates the five human-readable CSV files that make up a
 * timetable. Every error is collected (not fail-fast) and reported with the
 * 1-based source row number (header is row 1, so the first data row is 2).
 */
public final class CsvLoader {

    private static final Pattern TIME = Pattern.compile("^(\\d{1,3}):([0-5]\\d):([0-5]\\d)$");

    public static long parseTime(String s) {
        Matcher m = TIME.matcher(s.trim());
        if (!m.matches()) throw new IllegalArgumentException("bad time '" + s + "', expected H+:MM:SS");
        long h = Long.parseLong(m.group(1));
        long min = Long.parseLong(m.group(2));
        long sec = Long.parseLong(m.group(3));
        return h * 3600 + min * 60 + sec;
    }

    public static String formatTime(long totalSec) {
        long h = totalSec / 3600;
        long min = (totalSec % 3600) / 60;
        long sec = totalSec % 60;
        return String.format("%02d:%02d:%02d", h, min, sec);
    }

    /** Loads data/<name>.csv files from dataDir, validating as it goes. */
    public static Timetable load(Path dataDir) throws IOException {
        List<String> errors = new ArrayList<>();

        List<Stop> stops = loadStops(dataDir.resolve("stops.csv"), errors);
        Set<String> stopIds = new HashSet<>();
        for (Stop s : stops) stopIds.add(s.id());

        List<Trip> trips = loadTrips(dataDir.resolve("trips.csv"), errors);
        Set<String> tripIds = new HashSet<>();
        for (Trip t : trips) tripIds.add(t.id());

        List<StopTime> stopTimes = loadStopTimes(dataDir.resolve("stop_times.csv"), errors, stopIds, tripIds);
        List<Transfer> transfers = loadTransfers(dataDir.resolve("transfers.csv"), errors, stopIds);
        List<Footpath> footpaths = loadFootpaths(dataDir.resolve("footpaths.csv"), errors, stopIds);

        checkTripTimeOrdering(stopTimes, errors);

        if (!errors.isEmpty()) throw new ValidationException(errors);
        return new Timetable(stops, trips, stopTimes, transfers, footpaths);
    }

    // ---- individual file loaders -------------------------------------------------

    private static List<Stop> loadStops(Path file, List<String> errors) throws IOException {
        List<Stop> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        for (int i = 1; i < lines.size(); i++) {
            int row = i + 1;
            String line = lines.get(i);
            if (line.isBlank()) continue;
            String[] c = line.split(",", -1);
            if (c.length < 4) { errors.add("stops.csv row " + row + ": expected 4 columns, got " + c.length); continue; }
            String id = c[0].trim();
            if (id.isEmpty()) { errors.add("stops.csv row " + row + ": empty stop id"); continue; }
            if (!seen.add(id)) { errors.add("stops.csv row " + row + ": duplicate stop id '" + id + "'"); continue; }
            try {
                double lat = Double.parseDouble(c[2].trim());
                double lon = Double.parseDouble(c[3].trim());
                out.add(new Stop(id, c[1].trim(), lat, lon));
            } catch (NumberFormatException e) {
                errors.add("stops.csv row " + row + ": bad lat/lon");
            }
        }
        return out;
    }

    private static List<Trip> loadTrips(Path file, List<String> errors) throws IOException {
        List<Trip> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        for (int i = 1; i < lines.size(); i++) {
            int row = i + 1;
            String line = lines.get(i);
            if (line.isBlank()) continue;
            String[] c = line.split(",", -1);
            if (c.length < 4) { errors.add("trips.csv row " + row + ": expected 4 columns, got " + c.length); continue; }
            String id = c[0].trim();
            if (id.isEmpty()) { errors.add("trips.csv row " + row + ": empty trip id"); continue; }
            if (!seen.add(id)) { errors.add("trips.csv row " + row + ": duplicate trip id '" + id + "'"); continue; }
            TripType type;
            try {
                type = TripType.valueOf(c[2].trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                errors.add("trips.csv row " + row + ": unknown trip type '" + c[2] + "'");
                continue;
            }
            boolean loop = Boolean.parseBoolean(c[3].trim());
            out.add(new Trip(id, c[1].trim(), type, loop));
        }
        return out;
    }

    private static List<StopTime> loadStopTimes(Path file, List<String> errors, Set<String> stopIds, Set<String> tripIds) throws IOException {
        List<StopTime> out = new ArrayList<>();
        Set<String> seenTripSeq = new HashSet<>();
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        for (int i = 1; i < lines.size(); i++) {
            int row = i + 1;
            String line = lines.get(i);
            if (line.isBlank()) continue;
            String[] c = line.split(",", -1);
            if (c.length < 5) { errors.add("stop_times.csv row " + row + ": expected 5 columns, got " + c.length); continue; }
            String tripId = c[0].trim();
            String stopId = c[2].trim();
            boolean ok = true;
            if (!tripIds.contains(tripId)) { errors.add("stop_times.csv row " + row + ": unknown trip_id '" + tripId + "'"); ok = false; }
            if (!stopIds.contains(stopId)) { errors.add("stop_times.csv row " + row + ": unknown stop_id '" + stopId + "'"); ok = false; }
            int seq;
            try { seq = Integer.parseInt(c[1].trim()); }
            catch (NumberFormatException e) { errors.add("stop_times.csv row " + row + ": bad sequence number"); continue; }
            String key = tripId + "#" + seq;
            if (!seenTripSeq.add(key)) { errors.add("stop_times.csv row " + row + ": duplicate (trip,sequence) " + key); ok = false; }
            long arr, dep;
            try {
                arr = parseTime(c[3].trim());
                dep = parseTime(c[4].trim());
            } catch (IllegalArgumentException e) {
                errors.add("stop_times.csv row " + row + ": " + e.getMessage());
                continue;
            }
            if (arr < 0 || dep < 0) { errors.add("stop_times.csv row " + row + ": negative time"); ok = false; }
            if (dep < arr) { errors.add("stop_times.csv row " + row + ": departure before arrival (impossible time)"); ok = false; }
            if (ok) out.add(new StopTime(tripId, seq, stopId, arr, dep));
        }
        return out;
    }

    private static List<Transfer> loadTransfers(Path file, List<String> errors, Set<String> stopIds) throws IOException {
        List<Transfer> out = new ArrayList<>();
        if (!Files.exists(file)) return out;
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        for (int i = 1; i < lines.size(); i++) {
            int row = i + 1;
            String line = lines.get(i);
            if (line.isBlank()) continue;
            String[] c = line.split(",", -1);
            if (c.length < 2) { errors.add("transfers.csv row " + row + ": expected 2 columns, got " + c.length); continue; }
            String stopId = c[0].trim();
            if (!stopIds.contains(stopId)) { errors.add("transfers.csv row " + row + ": unknown stop_id '" + stopId + "'"); continue; }
            long sec;
            try { sec = Long.parseLong(c[1].trim()); }
            catch (NumberFormatException e) { errors.add("transfers.csv row " + row + ": bad min_transfer_seconds"); continue; }
            if (sec < 0) { errors.add("transfers.csv row " + row + ": negative transfer duration"); continue; }
            out.add(new Transfer(stopId, sec));
        }
        return out;
    }

    private static List<Footpath> loadFootpaths(Path file, List<String> errors, Set<String> stopIds) throws IOException {
        List<Footpath> out = new ArrayList<>();
        if (!Files.exists(file)) return out;
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        for (int i = 1; i < lines.size(); i++) {
            int row = i + 1;
            String line = lines.get(i);
            if (line.isBlank()) continue;
            String[] c = line.split(",", -1);
            if (c.length < 3) { errors.add("footpaths.csv row " + row + ": expected 3 columns, got " + c.length); continue; }
            String from = c[0].trim(), to = c[1].trim();
            if (!stopIds.contains(from)) { errors.add("footpaths.csv row " + row + ": unknown from_stop_id '" + from + "'"); continue; }
            if (!stopIds.contains(to)) { errors.add("footpaths.csv row " + row + ": unknown to_stop_id '" + to + "'"); continue; }
            long sec;
            try { sec = Long.parseLong(c[2].trim()); }
            catch (NumberFormatException e) { errors.add("footpaths.csv row " + row + ": bad walk_seconds"); continue; }
            if (sec < 0) { errors.add("footpaths.csv row " + row + ": negative walk duration"); continue; }
            out.add(new Footpath(from, to, sec));
        }
        return out;
    }

    /** A trip's stop_times must be non-decreasing in time as sequence increases. */
    private static void checkTripTimeOrdering(List<StopTime> stopTimes, List<String> errors) {
        Map<String, List<StopTime>> byTrip = new LinkedHashMap<>();
        for (StopTime st : stopTimes) byTrip.computeIfAbsent(st.tripId(), k -> new ArrayList<>()).add(st);
        for (var e : byTrip.entrySet()) {
            List<StopTime> list = new ArrayList<>(e.getValue());
            list.sort(Comparator.comparingInt(StopTime::sequence));
            for (int i = 1; i < list.size(); i++) {
                StopTime prev = list.get(i - 1), cur = list.get(i);
                if (cur.arrivalSec() < prev.departureSec()) {
                    errors.add("stop_times.csv trip '" + e.getKey() + "': sequence " + cur.sequence()
                            + " arrives (" + formatTime(cur.arrivalSec()) + ") before sequence " + prev.sequence()
                            + " departs (" + formatTime(prev.departureSec()) + ") -- impossible time");
                }
            }
        }
    }
}
