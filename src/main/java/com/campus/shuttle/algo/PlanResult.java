package com.campus.shuttle.algo;

import java.util.List;

public record PlanResult(Outcome outcome, String message, long departSec, long arriveSec,
                          List<Leg> legs, int transferCount, long totalWaitSec, long totalWalkSec) {

    public static PlanResult error(Outcome outcome, String message) {
        return new PlanResult(outcome, message, -1, -1, List.of(), 0, 0, 0);
    }
}
