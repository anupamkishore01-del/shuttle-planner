package com.campus.shuttle.cli;

import com.campus.shuttle.algo.*;
import com.campus.shuttle.io.CsvLoader;

final class ConsoleWriter {
    static String write(PlanResult r) {
        StringBuilder sb = new StringBuilder();
        if (r.outcome() != Outcome.OK) {
            sb.append("[").append(r.outcome()).append("] ").append(r.message()).append("\n");
            return sb.toString();
        }
        sb.append("Depart  : ").append(CsvLoader.formatTime(r.departSec())).append("\n");
        sb.append("Arrive  : ").append(CsvLoader.formatTime(r.arriveSec())).append("\n");
        sb.append("Transfers: ").append(r.transferCount())
          .append("   Wait: ").append(r.totalWaitSec()).append("s")
          .append("   Walk: ").append(r.totalWalkSec()).append("s\n");
        sb.append("Itinerary:\n");
        for (Leg l : r.legs()) {
            String label = switch (l.type()) {
                case RIDE -> "RIDE " + l.tripId();
                case WALK -> "WALK";
                case WAIT -> "WAIT";
            };
            sb.append(String.format("  %-14s %-10s -> %-10s  %s -> %s%n",
                    label, l.fromStop(), l.toStop(),
                    CsvLoader.formatTime(l.startSec()), CsvLoader.formatTime(l.endSec())));
        }
        return sb.toString();
    }
}
