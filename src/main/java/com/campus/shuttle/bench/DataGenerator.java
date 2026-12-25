package com.campus.shuttle.bench;

import com.campus.shuttle.model.*;

import java.util.*;

/** Deterministic, seeded synthetic timetable generator for benchmarking. */
public final class DataGenerator {

    public record Generated(List<Stop> stops, List<Trip> trips, List<StopTime> stopTimes,
                             List<Transfer> transfers, List<Footpath> footpaths) {}

    public static Generated generate(long seed, int stopCount, int tripsPerRoute, int routeCount) {
        Random rnd = new Random(seed);
        List<Stop> stops = new ArrayList<>();
        for (int i = 0; i < stopCount; i++) {
            stops.add(new Stop("S" + i, "Stop " + i, 10 + rnd.nextDouble(), 76 + rnd.nextDouble()));
        }
        List<Trip> trips = new ArrayList<>();
        List<StopTime> stopTimes = new ArrayList<>();
        List<Transfer> transfers = new ArrayList<>();
        List<Footpath> footpaths = new ArrayList<>();

        int routeLen = Math.max(3, stopCount / 4);
        for (int r = 0; r < routeCount; r++) {
            // a route visits a random walk of distinct-ish stops
            int[] routeStops = new int[routeLen];
            for (int i = 0; i < routeLen; i++) routeStops[i] = rnd.nextInt(stopCount);
            for (int tnum = 0; tnum < tripsPerRoute; tnum++) {
                String tripId = "R" + r + "T" + tnum;
                long t0 = 6L * 3600 + tnum * 600L + rnd.nextInt(120);
                TripType type = switch (tnum % 3) { case 0 -> TripType.EXPRESS; case 1 -> TripType.LOCAL; default -> TripType.LAST; };
                trips.add(new Trip(tripId, "ROUTE" + r, type, false));
                long t = t0;
                for (int seq = 0; seq < routeLen; seq++) {
                    long arr = t;
                    long dep = arr + 20; // dwell
                    stopTimes.add(new StopTime(tripId, seq, "S" + routeStops[seq], arr, dep));
                    t = dep + 60 + rnd.nextInt(180); // travel time to next stop
                }
            }
        }
        for (int i = 0; i < stopCount; i++) transfers.add(new Transfer("S" + i, 90));
        for (int i = 0; i < Math.max(1, stopCount / 5); i++) {
            int a = rnd.nextInt(stopCount), b = rnd.nextInt(stopCount);
            if (a != b) footpaths.add(new Footpath("S" + a, "S" + b, 200 + rnd.nextInt(400)));
        }
        return new Generated(stops, trips, stopTimes, transfers, footpaths);
    }
}
