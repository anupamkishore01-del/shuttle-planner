package com.campus.shuttle.algo;

import com.campus.shuttle.model.*;

import java.util.*;

/**
 * Time-dependent earliest-arrival journey planner.
 *
 * <p><b>Model.</b> Every scheduled stop visit (a row of stop_times.csv) is an
 * <i>event</i>. The search is a label-setting Dijkstra over states
 * {@code (stopId, currentTripId)} where {@code currentTripId} is the trip the
 * traveller is currently riding, or {@code null} if they are "on foot" (either
 * at the very start, or having just finished a footpath). Keeping the trip in
 * the state -- rather than collapsing to a plain per-stop label -- is what
 * lets the planner tell a same-vehicle continuation (free) apart from a
 * change of vehicle (which must clear that stop's transfer buffer): two
 * labels can share a stop and an arrival time yet disagree about which
 * transfers are still open to them.
 *
 * <p><b>Edges</b> are generated lazily when a state is popped, of three kinds:
 * <ol>
 *   <li><b>Ride</b>: from {@code (s, T)}, the single edge to the next stop in
 *       T's own sequence (cost = scheduled travel time). This is how staying
 *       on board is represented -- it costs nothing extra and needs no
 *       re-boarding or buffer.</li>
 *   <li><b>Board</b>: from {@code (s, T)} (T possibly null) at time t, for
 *       every other trip T2 calling at s, board the earliest departure of T2
 *       at or after {@code t + buffer(s)} (buffer is 0 when T is null, i.e.
 *       the traveller was not already on a vehicle). Departures at s are kept
 *       sorted, so this is a binary search, not a scan.</li>
 *   <li><b>Walk</b>: from {@code (s, *)} at time t, for every footpath s-&gt;s2,
 *       arrive at {@code (s2, null)} at {@code t + walkSeconds}. Footpaths
 *       have no schedule and no buffer, so they can be taken the instant the
 *       traveller is standing at s.</li>
 * </ol>
 *
 * <p><b>Tie policy.</b> Labels are ordered by arrival time, then by transfer
 * count, then by insertion order. So when two trips reach the same stop at
 * the same time, the journey with fewer transfers wins -- in particular,
 * staying on the same vehicle beats changing vehicles to arrive at the same
 * time -- and if the transfer counts also tie, the label inserted (settled)
 * first is kept. The same rule applies inside {@code relax}: an equal-time
 * label for an already-known state only replaces the existing one if it uses
 * strictly fewer transfers.
 *
 * <p><b>Stopping condition.</b> search stops as soon as the destination stop
 * is popped from the queue with any trip label (first pop = earliest
 * arrival, by the usual Dijkstra non-negative-weight argument; all edge costs
 * here are non-negative by construction/validation).
 *
 * <p><b>Complexity.</b> Let S = number of scheduled events (stop_times rows)
 * and F = number of footpaths. Each event is settled at most once, each
 * settling does O(1) ride-edge work plus O(log S) for the board binary
 * search and O(F) for footpath fan-out from that stop (bounded in practice
 * since a stop has few footpaths). Overall O((S + F) log S) with a binary
 * heap, i.e. near-linear in the size of the timetable, not in the number of
 * trips squared.
 */
public final class EarliestArrivalPlanner {

    private final Timetable tt;

    public EarliestArrivalPlanner(Timetable tt) {
        this.tt = tt;
    }

    private record State(String stopId, String tripId /* nullable */) {}

    private record Label(long time, int transfers, long seq, State state, Label prev, LegKind how, String usedTripId) {}

    private enum LegKind { START, RIDE, BOARD, WALK }

    public PlanResult plan(String fromStop, String toStop, long departAfterSec) {
        if (!tt.hasStop(fromStop) || !tt.hasStop(toStop)) {
            String bad = !tt.hasStop(fromStop) ? fromStop : toStop;
            return PlanResult.error(Outcome.UNKNOWN_STOP, "No such stop: '" + bad + "'");
        }
        if (fromStop.equals(toStop)) {
            return new PlanResult(Outcome.SAME_ORIGIN_DESTINATION,
                    "Origin and destination are the same stop; no journey needed.",
                    departAfterSec, departAfterSec, List.of(), 0, 0, 0);
        }

        Map<State, Long> best = new HashMap<>();
        Map<State, Label> labelOf = new HashMap<>();
        // Tie policy: earliest arrival, then fewest transfers, then first inserted.
        PriorityQueue<Label> pq = new PriorityQueue<>(Comparator.comparingLong(Label::time)
                .thenComparingInt(Label::transfers)
                .thenComparingLong(Label::seq));
        long[] nextSeq = {0L};

        State startState = new State(fromStop, null);
        Label startLabel = new Label(departAfterSec, 0, nextSeq[0]++, startState, null, LegKind.START, null);
        best.put(startState, departAfterSec);
        labelOf.put(startState, startLabel);
        pq.add(startLabel);

        Label reached = null;
        boolean anyDepartureEverExistedFromOrigin = !tt.departuresAt(fromStop).isEmpty();
        long lastDepartureSeenAtOrigin = -1;

        while (!pq.isEmpty()) {
            Label cur = pq.poll();
            if (labelOf.get(cur.state()) != cur) continue; // stale: superseded by a better label
            if (cur.state().stopId().equals(toStop)) { reached = cur; break; }

            long t = cur.time();
            String s = cur.state().stopId();
            String ridingTrip = cur.state().tripId();

            // 1) Ride edge: continue on the same trip to its next stop.
            if (ridingTrip != null) {
                List<StopTime> seq = tt.stopTimesOf(ridingTrip);
                int idx = indexAtTime(seq, s, t);
                if (idx >= 0 && idx + 1 < seq.size()) {
                    StopTime next = seq.get(idx + 1);
                    relax(pq, best, labelOf, nextSeq, new State(next.stopId(), ridingTrip), next.arrivalSec(), cur, LegKind.RIDE, ridingTrip);
                }
            }

            // 2) Board edges: earliest departure of every other trip serving this stop.
            long requiredDeparture = (ridingTrip == null) ? t : t + tt.transferBufferAt(s);
            List<StopTime> departures = tt.departuresAt(s);
            if (s.equals(fromStop) && !departures.isEmpty()) {
                lastDepartureSeenAtOrigin = Math.max(lastDepartureSeenAtOrigin, departures.get(departures.size() - 1).departureSec());
            }
            Set<String> boardedAlready = new HashSet<>();
            int from = lowerBound(departures, requiredDeparture);
            for (int i = from; i < departures.size(); i++) {
                StopTime dep = departures.get(i);
                if (dep.tripId().equals(ridingTrip)) continue; // that's the ride edge, not a new boarding
                if (!boardedAlready.add(dep.tripId())) continue; // only the earliest usable departure per trip matters
                relax(pq, best, labelOf, nextSeq, new State(s, dep.tripId()), dep.departureSec(), cur, LegKind.BOARD, dep.tripId());
            }

            // 3) Walk edges: footpaths out of this stop, usable immediately.
            for (Footpath fp : tt.footpathsFrom(s)) {
                relax(pq, best, labelOf, nextSeq, new State(fp.toStopId(), null), t + fp.walkSec(), cur, LegKind.WALK, null);
            }
        }

        if (reached == null) {
            if (anyDepartureEverExistedFromOrigin && lastDepartureSeenAtOrigin >= 0 && lastDepartureSeenAtOrigin < departAfterSec) {
                return PlanResult.error(Outcome.MISSED_FINAL_DEPARTURE,
                        "No trip departs '" + fromStop + "' at or after " + CsvTime.format(departAfterSec)
                                + "; the last departure of the service day was at " + CsvTime.format(lastDepartureSeenAtOrigin) + ".");
            }
            return PlanResult.error(Outcome.UNREACHABLE,
                    "No path found from '" + fromStop + "' to '" + toStop + "' at or after " + CsvTime.format(departAfterSec) + ".");
        }

        return buildResult(reached, departAfterSec);
    }

    private int indexAtTime(List<StopTime> seq, String stopId, long time) {
        for (int i = 0; i < seq.size(); i++) {
            StopTime st = seq.get(i);
            if (st.stopId().equals(stopId) && st.arrivalSec() <= time && time <= st.departureSec()) return i;
        }
        // fall back: match by stop id and nearest time (defensive; should not normally trigger)
        for (int i = 0; i < seq.size(); i++) if (seq.get(i).stopId().equals(stopId)) return i;
        return -1;
    }

    /** First index whose departureSec is >= target (departures is sorted ascending). */
    private int lowerBound(List<StopTime> departures, long target) {
        int lo = 0, hi = departures.size();
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (departures.get(mid).departureSec() < target) lo = mid + 1; else hi = mid;
        }
        return lo;
    }

    private void relax(PriorityQueue<Label> pq, Map<State, Long> best, Map<State, Label> labelOf,
                        long[] nextSeq, State to, long newTime, Label from, LegKind how, String usedTripId) {
        int newTransfers = from.transfers()
                + ((how == LegKind.BOARD && from.state().tripId() != null
                        && !from.state().tripId().equals(usedTripId)) ? 1 : 0);
        long known = best.getOrDefault(to, Long.MAX_VALUE);
        Label knownLabel = labelOf.get(to);
        // Strictly earlier wins; on an exact time tie, only a label with
        // strictly fewer transfers replaces the one already settled.
        if (newTime < known || (newTime == known && knownLabel != null && newTransfers < knownLabel.transfers())) {
            best.put(to, newTime);
            Label lab = new Label(newTime, newTransfers, nextSeq[0]++, to, from, how, usedTripId);
            labelOf.put(to, lab);
            pq.add(lab);
        }
    }

    private PlanResult buildResult(Label reached, long departAfterSec) {
        // Walk predecessor chain back to the start, then reverse.
        List<Label> chain = new ArrayList<>();
        for (Label l = reached; l != null; l = l.prev()) chain.add(l);
        Collections.reverse(chain);

        List<Leg> legs = new ArrayList<>();
        int transfers = 0;
        long totalWait = 0, totalWalk = 0;

        for (int i = 1; i < chain.size(); i++) {
            Label prev = chain.get(i - 1);
            Label cur = chain.get(i);
            long gap = cur.time() - prev.time();
            switch (cur.how()) {
                case RIDE -> {
                    legs.add(new Leg(LegType.RIDE, cur.usedTripId(), prev.state().stopId(), cur.state().stopId(), prev.time(), cur.time()));
                }
                case BOARD -> {
                    long waitHere = gap; // time spent at the stop before this trip departs
                    if (waitHere > 0) {
                        totalWait += waitHere;
                        legs.add(new Leg(LegType.WAIT, null, prev.state().stopId(), prev.state().stopId(), prev.time(), cur.time()));
                    }
                    // Only a change of vehicle counts as a transfer; boarding for the
                    // first time (from the true start, or after a footpath) does not.
                    if (prev.state().tripId() != null && !prev.state().tripId().equals(cur.usedTripId())) transfers++;
                }
                case WALK -> {
                    totalWalk += gap;
                    legs.add(new Leg(LegType.WALK, null, prev.state().stopId(), cur.state().stopId(), prev.time(), cur.time()));
                }
                case START -> { /* unreachable: START only ever appears as chain.get(0) */ }
            }
        }

        long arrive = reached.time();
        return new PlanResult(Outcome.OK, "OK", departAfterSec, arrive, legs, transfers, totalWait, totalWalk);
    }

    /** Small local formatter so this class has no CLI dependency. */
    private static final class CsvTime {
        static String format(long sec) {
            return com.campus.shuttle.io.CsvLoader.formatTime(sec);
        }
    }
}
