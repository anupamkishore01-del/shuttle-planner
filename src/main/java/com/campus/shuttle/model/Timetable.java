package com.campus.shuttle.model;

import java.util.*;

/** Immutable, validated in-memory timetable, indexed for fast planner access. */
public final class Timetable {
    private final Map<String, Stop> stops;
    private final Map<String, Trip> trips;
    private final List<StopTime> stopTimes;
    private final Map<String, List<StopTime>> stopTimesByTrip;   // ordered by sequence
    private final Map<String, List<StopTime>> departuresByStop;  // ordered by departureSec
    private final Map<String, Long> transferBufferByStop;
    private final Map<String, List<Footpath>> footpathsByOrigin;

    public Timetable(Collection<Stop> stops, Collection<Trip> trips, Collection<StopTime> stopTimes,
                      Collection<Transfer> transfers, Collection<Footpath> footpaths) {
        Map<String, Stop> stopMap = new LinkedHashMap<>();
        for (Stop s : stops) stopMap.put(s.id(), s);
        this.stops = Collections.unmodifiableMap(stopMap);

        Map<String, Trip> tripMap = new LinkedHashMap<>();
        for (Trip t : trips) tripMap.put(t.id(), t);
        this.trips = Collections.unmodifiableMap(tripMap);

        this.stopTimes = List.copyOf(stopTimes);

        Map<String, List<StopTime>> byTrip = new LinkedHashMap<>();
        for (StopTime st : stopTimes) byTrip.computeIfAbsent(st.tripId(), k -> new ArrayList<>()).add(st);
        for (List<StopTime> list : byTrip.values()) list.sort(Comparator.comparingInt(StopTime::sequence));
        Map<String, List<StopTime>> byTripFinal = new LinkedHashMap<>();
        for (var e : byTrip.entrySet()) byTripFinal.put(e.getKey(), Collections.unmodifiableList(e.getValue()));
        this.stopTimesByTrip = Collections.unmodifiableMap(byTripFinal);

        Map<String, List<StopTime>> byStop = new LinkedHashMap<>();
        for (StopTime st : stopTimes) byStop.computeIfAbsent(st.stopId(), k -> new ArrayList<>()).add(st);
        for (List<StopTime> list : byStop.values()) list.sort(Comparator.comparingLong(StopTime::departureSec));
        Map<String, List<StopTime>> byStopFinal = new LinkedHashMap<>();
        for (var e : byStop.entrySet()) byStopFinal.put(e.getKey(), Collections.unmodifiableList(e.getValue()));
        this.departuresByStop = Collections.unmodifiableMap(byStopFinal);

        Map<String, Long> bufferMap = new LinkedHashMap<>();
        for (Transfer tr : transfers) bufferMap.put(tr.stopId(), tr.minTransferSec());
        this.transferBufferByStop = Collections.unmodifiableMap(bufferMap);

        Map<String, List<Footpath>> fpMap = new LinkedHashMap<>();
        for (Footpath fp : footpaths) fpMap.computeIfAbsent(fp.fromStopId(), k -> new ArrayList<>()).add(fp);
        Map<String, List<Footpath>> fpFinal = new LinkedHashMap<>();
        for (var e : fpMap.entrySet()) fpFinal.put(e.getKey(), Collections.unmodifiableList(e.getValue()));
        this.footpathsByOrigin = Collections.unmodifiableMap(fpFinal);
    }

    public boolean hasStop(String stopId) { return stops.containsKey(stopId); }
    public Stop stop(String stopId) { return stops.get(stopId); }
    public Collection<Stop> allStops() { return stops.values(); }
    public Trip trip(String tripId) { return trips.get(tripId); }
    public List<StopTime> stopTimesOf(String tripId) { return stopTimesByTrip.getOrDefault(tripId, List.of()); }
    public List<StopTime> departuresAt(String stopId) { return departuresByStop.getOrDefault(stopId, List.of()); }
    public List<Footpath> footpathsFrom(String stopId) { return footpathsByOrigin.getOrDefault(stopId, List.of()); }
    public long transferBufferAt(String stopId) { return transferBufferByStop.getOrDefault(stopId, 0L); }
    public int stopTimeCount() { return stopTimes.size(); }
    public int tripCount() { return trips.size(); }
    public int stopCount() { return stops.size(); }

    /** Index within a trip's ordered stop_times at which the given sequence occurs, or -1. */
    public int indexInTrip(String tripId, int sequence) {
        List<StopTime> list = stopTimesOf(tripId);
        for (int i = 0; i < list.size(); i++) if (list.get(i).sequence() == sequence) return i;
        return -1;
    }
}
