package com.campus.shuttle.tools;

import com.campus.shuttle.algo.*;
import com.campus.shuttle.model.Timetable;

import java.util.List;

/** Re-checks that a PlanResult's legs are individually and jointly feasible. */
public final class PathValidator {

    public static String checkFeasible(Timetable tt, PlanResult r) {
        if (r.outcome() != Outcome.OK) return null; // nothing to check
        List<Leg> legs = r.legs();
        if (legs.isEmpty()) return (r.arriveSec() == r.departSec()) ? null : "empty leg list but times differ";

        long runningTime = r.departSec();
        String runningStop = legs.get(0).fromStop();
        long sumDurations = 0;

        for (Leg l : legs) {
            if (l.startSec() < runningTime) return "leg starts before previous leg ended: " + l;
            if (!l.fromStop().equals(runningStop)) return "leg does not continue from previous stop: " + l;
            if (l.endSec() < l.startSec()) return "leg has negative duration: " + l;
            sumDurations += l.durationSec();

            switch (l.type()) {
                case RIDE -> {
                    List<com.campus.shuttle.model.StopTime> seq = tt.stopTimesOf(l.tripId());
                    boolean foundDep = false, foundArr = false;
                    for (int i = 0; i + 1 < seq.size(); i++) {
                        if (seq.get(i).stopId().equals(l.fromStop()) && seq.get(i).departureSec() == l.startSec()
                                && seq.get(i + 1).stopId().equals(l.toStop()) && seq.get(i + 1).arrivalSec() == l.endSec()) {
                            foundDep = true; foundArr = true;
                        }
                    }
                    if (!foundDep || !foundArr) return "RIDE leg does not match any scheduled hop: " + l;
                }
                case WALK -> {
                    boolean found = tt.footpathsFrom(l.fromStop()).stream()
                            .anyMatch(fp -> fp.toStopId().equals(l.toStop()) && fp.walkSec() == l.durationSec());
                    if (!found) return "WALK leg does not match any footpath: " + l;
                }
                case WAIT -> {
                    if (!l.fromStop().equals(l.toStop())) return "WAIT leg should not move stops: " + l;
                }
            }
            runningTime = l.endSec();
            runningStop = l.toStop();
        }

        if (!runningStop.equals(legFinalStop(legs))) return "final stop mismatch";
        if (runningTime != r.arriveSec()) return "sum of legs does not add up to reported arrival time ("
                + runningTime + " != " + r.arriveSec() + ")";
        return null; // feasible
    }

    private static String legFinalStop(List<Leg> legs) {
        return legs.get(legs.size() - 1).toStop();
    }
}
