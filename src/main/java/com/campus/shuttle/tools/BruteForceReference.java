package com.campus.shuttle.tools;

import com.campus.shuttle.model.*;

import java.util.*;

/**
 * Independent reference implementation used only for testing, never by the
 * CLI. Deliberately uses a different technique (a sorted full-timetable scan,
 * in the style of the Connection Scan Algorithm) rather than the planner's
 * Dijkstra-over-labels approach, so the two can be differentially tested
 * against each other: a bug shared by both would have to be a bug in the
 * *rules* (CSV data or requirements), not in either search implementation.
 */
public final class BruteForceReference {

    private final Timetable tt;

    public BruteForceReference(Timetable tt) {
        this.tt = tt;
    }

    /** Returns the earliest arrival time at {@code to}, or empty if unreachable. */
    public OptionalLong earliestArrival(String from, String to, long departAfter) {
        if (!tt.hasStop(from) || !tt.hasStop(to)) return OptionalLong.empty();
        if (from.equals(to)) return OptionalLong.of(departAfter);

        Map<String, Long> earliest = new HashMap<>();
        Map<String, String> viaTrip = new HashMap<>(); // null-valued entries mean "via foot"
        Set<String> tripReached = new HashSet<>();

        earliest.put(from, departAfter);
        viaTrip.put(from, null);
        relaxFootpathsFixpoint(earliest, viaTrip);

        // Build the full connection list: every (i -> i+1) hop within every trip.
        List<Connection> connections = new ArrayList<>();
        // We don't have a direct "all trips" accessor by design (Timetable only indexes
        // what the planner needs), so rebuild connections from departuresAt() per stop
        // instead: every stop_time is the departure end of exactly one connection
        // (except a trip's last stop, which has no outgoing connection).
        Map<String, List<StopTime>> byTrip = new HashMap<>();
        for (Stop s : tt.allStops()) {
            for (StopTime st : tt.departuresAt(s.id())) {
                byTrip.computeIfAbsent(st.tripId(), k -> new ArrayList<>()).add(st);
            }
        }
        for (var e : byTrip.entrySet()) {
            List<StopTime> seq = new ArrayList<>(e.getValue());
            seq.sort(Comparator.comparingInt(StopTime::sequence));
            for (int i = 0; i + 1 < seq.size(); i++) {
                connections.add(new Connection(e.getKey(), seq.get(i).stopId(), seq.get(i).departureSec(),
                        seq.get(i + 1).stopId(), seq.get(i + 1).arrivalSec()));
            }
        }
        connections.sort(Comparator.comparingLong(c -> c.depTime));

        boolean changed = true;
        // Re-scan until stable: footpath relaxations can unlock earlier connections
        // out of order on later passes, so iterate to a fixpoint (bounded by stop count).
        for (int pass = 0; pass < tt.stopCount() + 2 && changed; pass++) {
            changed = false;
            for (Connection c : connections) {
                if (c.depTime < departAfter && !tripReached.contains(c.tripId)) continue;
                long requiredBuffer;
                Long depStopEarliest = earliest.get(c.depStop);
                boolean alreadyOnTrip = tripReached.contains(c.tripId);
                boolean canBoard;
                if (alreadyOnTrip) {
                    canBoard = true;
                } else if (depStopEarliest != null) {
                    String via = viaTrip.get(c.depStop);
                    requiredBuffer = (via == null) ? 0 : tt.transferBufferAt(c.depStop);
                    canBoard = depStopEarliest + requiredBuffer <= c.depTime;
                } else {
                    canBoard = false;
                }
                if (canBoard) {
                    if (!alreadyOnTrip) tripReached.add(c.tripId);
                    Long cur = earliest.get(c.arrStop);
                    if (cur == null || c.arrTime < cur) {
                        earliest.put(c.arrStop, c.arrTime);
                        viaTrip.put(c.arrStop, c.tripId);
                        changed = true;
                    }
                }
            }
            if (relaxFootpathsFixpoint(earliest, viaTrip)) changed = true;
        }

        Long result = earliest.get(to);
        return result == null ? OptionalLong.empty() : OptionalLong.of(result);
    }

    private boolean relaxFootpathsFixpoint(Map<String, Long> earliest, Map<String, String> viaTrip) {
        boolean anyChange = false;
        boolean changed = true;
        while (changed) {
            changed = false;
            for (String stopId : new ArrayList<>(earliest.keySet())) {
                long t = earliest.get(stopId);
                for (Footpath fp : tt.footpathsFrom(stopId)) {
                    long arr = t + fp.walkSec();
                    Long cur = earliest.get(fp.toStopId());
                    if (cur == null || arr < cur) {
                        earliest.put(fp.toStopId(), arr);
                        viaTrip.put(fp.toStopId(), null);
                        changed = true;
                        anyChange = true;
                    }
                }
            }
        }
        return anyChange;
    }

    private record Connection(String tripId, String depStop, long depTime, String arrStop, long arrTime) {}
}
