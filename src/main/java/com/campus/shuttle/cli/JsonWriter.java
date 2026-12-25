package com.campus.shuttle.cli;

import com.campus.shuttle.algo.*;
import com.campus.shuttle.io.CsvLoader;

import java.util.List;

/** Hand-rolled minimal JSON serialization -- no external dependency needed. */
final class JsonWriter {

    static String quote(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                default -> sb.append(c);
            }
        }
        return sb.append('"').toString();
    }

    static String write(PlanResult r) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\n");
        sb.append("  \"outcome\": ").append(quote(r.outcome().name())).append(",\n");
        sb.append("  \"message\": ").append(quote(r.message())).append(",\n");
        if (r.outcome() == Outcome.OK) {
            sb.append("  \"departTime\": ").append(quote(CsvLoader.formatTime(r.departSec()))).append(",\n");
            sb.append("  \"arriveTime\": ").append(quote(CsvLoader.formatTime(r.arriveSec()))).append(",\n");
            sb.append("  \"transferCount\": ").append(r.transferCount()).append(",\n");
            sb.append("  \"totalWaitSeconds\": ").append(r.totalWaitSec()).append(",\n");
            sb.append("  \"totalWalkSeconds\": ").append(r.totalWalkSec()).append(",\n");
            sb.append("  \"legs\": [\n");
            List<Leg> legs = r.legs();
            for (int i = 0; i < legs.size(); i++) {
                Leg l = legs.get(i);
                sb.append("    {");
                sb.append("\"type\": ").append(quote(l.type().name())).append(", ");
                sb.append("\"trip\": ").append(l.tripId() == null ? "null" : quote(l.tripId())).append(", ");
                sb.append("\"from\": ").append(quote(l.fromStop())).append(", ");
                sb.append("\"to\": ").append(quote(l.toStop())).append(", ");
                sb.append("\"start\": ").append(quote(CsvLoader.formatTime(l.startSec()))).append(", ");
                sb.append("\"end\": ").append(quote(CsvLoader.formatTime(l.endSec())));
                sb.append("}").append(i == legs.size() - 1 ? "\n" : ",\n");
            }
            sb.append("  ]\n");
        }
        sb.append("}\n");
        return sb.toString();
    }
}
