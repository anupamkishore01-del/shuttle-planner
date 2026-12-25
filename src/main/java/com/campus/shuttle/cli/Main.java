package com.campus.shuttle.cli;

import com.campus.shuttle.algo.EarliestArrivalPlanner;
import com.campus.shuttle.algo.PlanResult;
import com.campus.shuttle.io.CsvLoader;
import com.campus.shuttle.io.ValidationException;
import com.campus.shuttle.model.Timetable;

import java.nio.file.Path;
import java.util.*;

/**
 * Entry point. Usage:
 *   java -jar shuttle-planner.jar validate [--data DIR]
 *   java -jar shuttle-planner.jar plan --from STOP --to STOP --time HH:MM:SS [--data DIR] [--format text|json]
 */
public final class Main {

    public static void main(String[] args) {
        if (args.length == 0) {
            printUsage();
            System.exit(2);
        }
        String command = args[0];
        Map<String, String> opts = parseOpts(Arrays.copyOfRange(args, 1, args.length));
        Path dataDir = Path.of(opts.getOrDefault("data", "data"));

        switch (command) {
            case "validate" -> runValidate(dataDir);
            case "plan" -> runPlan(dataDir, opts);
            default -> {
                System.err.println("Unknown command: " + command);
                printUsage();
                System.exit(2);
            }
        }
    }

    private static void runValidate(Path dataDir) {
        try {
            Timetable tt = CsvLoader.load(dataDir);
            System.out.println("OK: " + tt.stopCount() + " stops, " + tt.tripCount() + " trips, "
                    + tt.stopTimeCount() + " scheduled stop-time events. Timetable is valid.");
        } catch (ValidationException ve) {
            System.out.println("INVALID: " + ve.errors().size() + " problem(s) found:");
            for (String e : ve.errors()) System.out.println("  - " + e);
            System.exit(1);
        } catch (Exception e) {
            System.err.println("Could not load data directory '" + dataDir + "': " + e.getMessage());
            System.exit(1);
        }
    }

    private static void runPlan(Path dataDir, Map<String, String> opts) {
        String from = opts.get("from");
        String to = opts.get("to");
        String time = opts.getOrDefault("time", "00:00:00");
        String format = opts.getOrDefault("format", "text");
        if (from == null || to == null) {
            System.err.println("plan requires --from and --to");
            System.exit(2);
            return;
        }
        Timetable tt;
        try {
            tt = CsvLoader.load(dataDir);
        } catch (ValidationException ve) {
            System.out.println("Cannot plan: timetable failed validation (" + ve.errors().size() + " problem(s)). Run 'validate' for details.");
            System.exit(1);
            return;
        } catch (Exception e) {
            System.err.println("Could not load data directory '" + dataDir + "': " + e.getMessage());
            System.exit(1);
            return;
        }
        long departSec;
        try {
            departSec = CsvLoader.parseTime(time);
        } catch (IllegalArgumentException e) {
            System.err.println("Bad --time value: " + e.getMessage());
            System.exit(2);
            return;
        }
        PlanResult result = new EarliestArrivalPlanner(tt).plan(from, to, departSec);
        if ("json".equalsIgnoreCase(format)) {
            System.out.print(JsonWriter.write(result));
        } else {
            System.out.print(ConsoleWriter.write(result));
        }
        System.exit(result.outcome() == com.campus.shuttle.algo.Outcome.OK ? 0 : 1);
    }

    private static Map<String, String> parseOpts(String[] args) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            if (a.startsWith("--")) {
                String key = a.substring(2);
                String val = (i + 1 < args.length && !args[i + 1].startsWith("--")) ? args[++i] : "true";
                m.put(key, val);
            }
        }
        return m;
    }

    private static void printUsage() {
        System.err.println("""
            Campus Shuttle Planner
              validate [--data DIR]
              plan --from STOP --to STOP --time HH:MM:SS [--data DIR] [--format text|json]
            """);
    }
}
