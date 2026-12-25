package com.campus.shuttle.algo;

/**
 * One leg of a journey. For RIDE, tripId is set and board/alight stops/times
 * describe that ride. For WALK, tripId is null and it is a footpath. WAIT legs
 * record idle time at a stop before boarding (shown separately from ride time
 * so the console/JSON output can report "waits" explicitly, as required).
 */
public record Leg(LegType type, String tripId, String fromStop, String toStop,
                   long startSec, long endSec) {
    public long durationSec() { return endSec - startSec; }
}
