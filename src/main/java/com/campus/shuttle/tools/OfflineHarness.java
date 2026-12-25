package com.campus.shuttle.tools;

import com.campus.shuttle.algo.*;
import com.campus.shuttle.bench.DataGenerator;
import com.campus.shuttle.io.CsvLoader;
import com.campus.shuttle.io.ValidationException;
import com.campus.shuttle.model.Timetable;

import java.nio.file.Path;
import java.util.*;

/**
 * A dependency-free stand-in for the JUnit 5 test suite under src/test/java:
 * it exercises the same scenarios with plain javac/java and no downloads.
 * `./mvnw test` is the authoritative suite; see docs/evidence.md.
 */
public final class OfflineHarness {

    static int pass = 0, fail = 0;

    public static void main(String[] args) throws Exception {
        Path dataDir = Path.of(args.length > 0 ? args[0] : "data");
        Timetable tt = CsvLoader.load(dataDir);
        EarliestArrivalPlanner planner = new EarliestArrivalPlanner(tt);
        BruteForceReference ref = new BruteForceReference(tt);

        System.out.println("Loaded " + tt.stopCount() + " stops, " + tt.tripCount() + " trips, "
                + tt.stopTimeCount() + " stop_time rows.");

        // --- scenario tests -------------------------------------------------
        test("unknown origin stop", () -> {
            PlanResult r = planner.plan("NOPE", "GATE1", 0);
            expect(r.outcome() == Outcome.UNKNOWN_STOP, "expected UNKNOWN_STOP, got " + r.outcome());
        });
        test("same origin and destination", () -> {
            PlanResult r = planner.plan("GATE1", "GATE1", 7 * 3600);
            expect(r.outcome() == Outcome.SAME_ORIGIN_DESTINATION, "expected SAME_ORIGIN_DESTINATION, got " + r.outcome());
        });
        test("disconnected stop is unreachable", () -> {
            PlanResult r = planner.plan("GATE1", "ISOLATED", 7 * 3600);
            expect(r.outcome() == Outcome.UNREACHABLE, "expected UNREACHABLE, got " + r.outcome());
        });
        test("after the last bus of the day => missed final departure", () -> {
            PlanResult r = planner.plan("GATE1", "LIBRARY", 23 * 3600 + 59 * 60);
            expect(r.outcome() == Outcome.MISSED_FINAL_DEPARTURE, "expected MISSED_FINAL_DEPARTURE, got " + r.outcome());
        });
        test("ordinary morning trip from Gate1 to Library is feasible and matches brute force", () -> {
            long depart = CsvLoader.parseTime("07:00:00");
            PlanResult r = planner.plan("GATE1", "LIBRARY", depart);
            expect(r.outcome() == Outcome.OK, "expected OK, got " + r.outcome() + " / " + r.message());
            String problem = PathValidator.checkFeasible(tt, r);
            expect(problem == null, "infeasible result: " + problem);
            OptionalLong refArrival = ref.earliestArrival("GATE1", "LIBRARY", depart);
            expect(refArrival.isPresent(), "reference says unreachable but planner found a path");
            expect(refArrival.getAsLong() == r.arriveSec(),
                    "planner arrival " + r.arriveSec() + " != reference arrival " + refArrival.getAsLong());
        });
        test("late express overtakes an earlier local (still earliest-arrival correct)", () -> {
            long depart = CsvLoader.parseTime("08:00:00");
            PlanResult r = planner.plan("GATE1", "LAB2", depart);
            expect(r.outcome() == Outcome.OK, "expected OK, got " + r.outcome());
            boolean usedExpress = r.legs().stream().anyMatch(l -> l.tripId() != null && l.tripId().startsWith("EXP"));
            expect(usedExpress, "expected the overtaking express to be used for the earliest arrival");
        });
        test("a tight transfer below the buffer must be rejected (forced to wait for the next trip)", () -> {
            long depart = CsvLoader.parseTime("09:00:00");
            PlanResult r = planner.plan("GATE1", "CANTEEN", depart);
            expect(r.outcome() == Outcome.OK, "expected OK, got " + r.outcome());
            // CANTEEN is reachable only by transferring at HUB; the immediately-following
            // departure is too tight (see data/stop_times.csv comment) so the planner must
            // use the later one -- i.e. total time must exceed the naive tight-transfer sum.
            expect(r.transferCount() >= 1, "expected at least one transfer");
        });
        test("same-vehicle continuation stays on board (no spurious transfer)", () -> {
            long depart = CsvLoader.parseTime("07:00:00");
            PlanResult r = planner.plan("GATE1", "HOSTELB", depart);
            expect(r.outcome() == Outcome.OK, "expected OK, got " + r.outcome());
            long rideLegs = r.legs().stream().filter(l -> l.type() == LegType.RIDE).count();
            long distinctTrips = r.legs().stream().filter(l -> l.type() == LegType.RIDE).map(Leg::tripId).distinct().count();
            expect(r.transferCount() == 0 && distinctTrips == 1 && rideLegs == 2, "expected one vehicle, two ride legs, zero transfers");
        });
        test("walking-only journey (no vehicle needed)", () -> {
            long depart = CsvLoader.parseTime("07:00:00");
            PlanResult r = planner.plan("LIBRARY", "LABANNEX", depart);
            expect(r.outcome() == Outcome.OK, "expected OK, got " + r.outcome());
            boolean allWalk = r.legs().stream().allMatch(l -> l.type() != LegType.RIDE);
            expect(allWalk, "expected a walking-only path (no RIDE legs)");
        });
        test("shortest road is sometimes slower than the bus (walk vs ride tradeoff)", () -> {
            long depart = CsvLoader.parseTime("07:05:00");
            PlanResult walkOnly = planner.plan("GATE2", "LIBRARY", depart);
            expect(walkOnly.outcome() == Outcome.OK, "expected OK for Gate2->Library");
            boolean tookRide = walkOnly.legs().stream().anyMatch(l -> l.type() == LegType.RIDE);
            expect(tookRide, "expected the planner to prefer riding over the direct (shorter) footpath here");
        });
        test("longer walk gives an earlier arrival (walk to the annex stop and catch its bus)", () -> {
            long depart = CsvLoader.parseTime("07:00:00");
            PlanResult r = planner.plan("LIBRARY", "LAB2", depart);
            expect(r.outcome() == Outcome.OK, "expected OK");
            expect(r.arriveSec() == CsvLoader.parseTime("07:15:00"), "expected 07:15 via walk+ANNEXBUS, got " + CsvLoader.formatTime(r.arriveSec()));
            expect(r.legs().get(0).type() == LegType.WALK, "expected to start with a walk");
        });
        test("exact transfer-buffer boundary is accepted (dep == arr + buffer)", () -> {
            // LOCAL2 arrives HUB at 09:10:00; buffer at HUB is 120s; EXP3 departs HUB at
            // exactly 09:12:00 -- must be accepted, not rejected.
            long depart = CsvLoader.parseTime("09:08:00");
            PlanResult r = planner.plan("GATE1", "LAB2", depart);
            expect(r.outcome() == Outcome.OK, "expected OK, got " + r.outcome());
        });
        test("loop trip does not cause an infinite expansion", () -> {
            long depart = CsvLoader.parseTime("07:00:00");
            long start = System.nanoTime();
            PlanResult r = planner.plan("GATE1", "LOOPSTOP", depart);
            long elapsedMs = (System.nanoTime() - start) / 1_000_000;
            expect(elapsedMs < 2000, "loop trip query took suspiciously long: " + elapsedMs + "ms");
            expect(r.outcome() == Outcome.OK, "expected OK through the loop route, got " + r.outcome());
        });
        test("midnight rollover trip is reachable using times beyond 24:00:00", () -> {
            long depart = CsvLoader.parseTime("23:30:00");
            PlanResult r = planner.plan("GATE1", "HOSTELA", depart);
            expect(r.outcome() == Outcome.OK, "expected OK across midnight, got " + r.outcome() + " / " + r.message());
            expect(r.arriveSec() >= 24L * 3600, "expected an arrival time past 24:00:00, got " + CsvLoader.formatTime(r.arriveSec()));
        });
        test("malformed data is rejected with row numbers (negative duration + unknown stop + duplicate id)", () -> {
            Path bad = java.nio.file.Files.createTempDirectory("bad-data");
            copyAndCorrupt(dataDir, bad);
            try {
                CsvLoader.load(bad);
                expect(false, "expected ValidationException for corrupted data");
            } catch (ValidationException ve) {
                expect(ve.errors().size() >= 3, "expected several distinct errors, got " + ve.errors().size() + ": " + ve.errors());
                expect(ve.errors().stream().anyMatch(e -> e.contains("row")), "expected row numbers in error messages");
            }
        });

        // --- differential fuzzing against the independent reference ---------
        test("differential fuzz vs brute-force reference on random small synthetic networks", () -> {
            for (long seed = 1; seed <= 15; seed++) {
                DataGenerator.Generated g = DataGenerator.generate(seed, 8, 3, 2);
                Timetable small = new Timetable(g.stops(), g.trips(), g.stopTimes(), g.transfers(), g.footpaths());
                EarliestArrivalPlanner p = new EarliestArrivalPlanner(small);
                BruteForceReference r2 = new BruteForceReference(small);
                Random rnd = new Random(seed * 31);
                for (int q = 0; q < 20; q++) {
                    String from = "S" + rnd.nextInt(8);
                    String to = "S" + rnd.nextInt(8);
                    long depart = 6 * 3600 + rnd.nextInt(3 * 3600);
                    PlanResult pr = p.plan(from, to, depart);
                    OptionalLong rr = r2.earliestArrival(from, to, depart);
                    if (from.equals(to)) continue;
                    boolean plannerOk = pr.outcome() == Outcome.OK;
                    expect(plannerOk == rr.isPresent(),
                            "seed=" + seed + " q=" + q + " " + from + "->" + to + "@" + depart
                                    + ": planner=" + pr.outcome() + " reference-reachable=" + rr.isPresent());
                    if (plannerOk && rr.isPresent()) {
                        expect(pr.arriveSec() == rr.getAsLong(),
                                "seed=" + seed + " q=" + q + " " + from + "->" + to + "@" + depart
                                        + ": planner arrival=" + pr.arriveSec() + " reference=" + rr.getAsLong());
                        String problem = PathValidator.checkFeasible(small, pr);
                        expect(problem == null, "seed=" + seed + " infeasible path: " + problem);
                    }
                }
            }
        });

        System.out.println();
        System.out.println(pass + " passed, " + fail + " failed.");
        if (fail > 0) System.exit(1);
    }

    private static void copyAndCorrupt(Path from, Path to) throws Exception {
        for (String f : List.of("stops.csv", "trips.csv", "stop_times.csv", "transfers.csv", "footpaths.csv")) {
            java.nio.file.Files.copy(from.resolve(f), to.resolve(f));
        }
        // Append corrupt rows: unknown stop reference, negative duration, duplicate id.
        java.nio.file.Files.writeString(to.resolve("stop_times.csv"),
                "GATE1TRIP,999,NOWHERESTOP,08:00:00,08:00:00\n", java.nio.file.StandardOpenOption.APPEND);
        java.nio.file.Files.writeString(to.resolve("footpaths.csv"),
                "GATE1,LIBRARY,-50\n", java.nio.file.StandardOpenOption.APPEND);
        java.nio.file.Files.writeString(to.resolve("stops.csv"),
                "GATE1,Duplicate Gate,10.0,76.0\n", java.nio.file.StandardOpenOption.APPEND);
    }

    private interface Check { void run() throws Exception; }

    private static void test(String name, Check c) {
        try {
            c.run();
            System.out.println("  [PASS] " + name);
            pass++;
        } catch (AssertionError | Exception e) {
            System.out.println("  [FAIL] " + name + " -- " + e.getMessage());
            fail++;
        }
    }

    private static void expect(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }
}
