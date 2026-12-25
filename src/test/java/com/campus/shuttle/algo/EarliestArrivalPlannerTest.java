package com.campus.shuttle.algo;

import com.campus.shuttle.io.CsvLoader;
import com.campus.shuttle.model.Stop;
import com.campus.shuttle.model.StopTime;
import com.campus.shuttle.model.Timetable;
import com.campus.shuttle.model.Transfer;
import com.campus.shuttle.model.Trip;
import com.campus.shuttle.model.TripType;
import com.campus.shuttle.tools.BruteForceReference;
import com.campus.shuttle.tools.PathValidator;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.file.Path;
import java.util.List;
import java.util.OptionalLong;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Authoritative JUnit 5 suite. Requires network access to Maven Central the
 * first time (to fetch junit-jupiter) -- run with {@code ./mvnw test}. This
 * class mirrors com.campus.shuttle.tools.OfflineHarness, a dependency-free
 * stand-in covering the same scenarios; see docs/evidence.md.
 */
class EarliestArrivalPlannerTest {

    static Timetable tt;
    static EarliestArrivalPlanner planner;
    static BruteForceReference reference;

    @BeforeAll
    static void load() throws Exception {
        tt = CsvLoader.load(Path.of("data"));
        planner = new EarliestArrivalPlanner(tt);
        reference = new BruteForceReference(tt);
    }

    @Test
    void unknownStopIsReportedExplicitly() {
        PlanResult r = planner.plan("NOPE", "GATE1", 0);
        assertEquals(Outcome.UNKNOWN_STOP, r.outcome());
    }

    @Test
    void sameOriginAndDestinationIsExplicit() {
        PlanResult r = planner.plan("GATE1", "GATE1", 7 * 3600);
        assertEquals(Outcome.SAME_ORIGIN_DESTINATION, r.outcome());
    }

    @Test
    void disconnectedStopIsUnreachable() {
        PlanResult r = planner.plan("GATE1", "ISOLATED", 7 * 3600);
        assertEquals(Outcome.UNREACHABLE, r.outcome());
    }

    @Test
    void afterLastBusIsMissedFinalDeparture() {
        PlanResult r = planner.plan("GATE1", "LIBRARY", 23 * 3600 + 59 * 60);
        assertEquals(Outcome.MISSED_FINAL_DEPARTURE, r.outcome());
    }

    @Test
    void lateExpressOvertakesEarlierLocal() {
        PlanResult r = planner.plan("GATE1", "LAB2", CsvLoader.parseTime("08:00:00"));
        assertEquals(Outcome.OK, r.outcome());
        assertTrue(r.legs().stream().anyMatch(l -> l.tripId() != null && l.tripId().startsWith("EXP")));
    }

    @Test
    void tightTransferBelowBufferIsRejected() {
        PlanResult r = planner.plan("GATE1", "CANTEEN", CsvLoader.parseTime("09:00:00"));
        assertEquals(Outcome.OK, r.outcome());
        assertFalse(r.legs().stream().anyMatch(l -> "HUBCANT_TIGHT".equals(l.tripId())),
                "must not use the too-tight departure");
        assertTrue(r.legs().stream().anyMatch(l -> "HUBCANT_OK".equals(l.tripId())));
    }

    @Test
    void exactTransferBoundaryIsAccepted() {
        PlanResult r = planner.plan("GATE1", "LAB2", CsvLoader.parseTime("09:08:00"));
        assertEquals(Outcome.OK, r.outcome());
        assertTrue(r.legs().stream().anyMatch(l -> "EXP3".equals(l.tripId())));
    }

    @Test
    void sameVehicleContinuationNeedsNoTransfer() {
        PlanResult r = planner.plan("GATE1", "HOSTELB", CsvLoader.parseTime("07:00:00"));
        assertEquals(Outcome.OK, r.outcome());
        assertEquals(0, r.transferCount());
    }

    /**
     * Tie policy (docs/interview.md): two journeys reach D at exactly 08:20 --
     * staying on STAY (A->B->D, 0 transfers) and changing at C from ALT1 to
     * ALT2 (1 transfer). The planner must keep the same-vehicle journey.
     * The ALT label for D is generated earlier in the search (C is reached at
     * 08:05, before B at 08:10), so this only passes if ties are broken by
     * transfer count, not by heap/insertion order alone.
     */
    @Test
    void tieAtDestinationPrefersStayingOnSameVehicle() {
        PlanResult r = new EarliestArrivalPlanner(tieTimetable(true))
                .plan("A", "D", CsvLoader.parseTime("08:00:00"));
        assertEquals(Outcome.OK, r.outcome());
        assertEquals(CsvLoader.parseTime("08:20:00"), r.arriveSec());
        assertEquals(0, r.transferCount(), "tie must prefer staying on the same vehicle");
        assertTrue(r.legs().stream()
                        .filter(l -> l.type() == LegType.RIDE)
                        .allMatch(l -> "STAY".equals(l.tripId())),
                "expected only STAY ride legs, got " + r.legs());

        // Prove the alternative really does tie on arrival time: without STAY,
        // the ALT1 -> ALT2 journey also arrives at 08:20, with 1 transfer.
        PlanResult altOnly = new EarliestArrivalPlanner(tieTimetable(false))
                .plan("A", "D", CsvLoader.parseTime("08:00:00"));
        assertEquals(Outcome.OK, altOnly.outcome());
        assertEquals(CsvLoader.parseTime("08:20:00"), altOnly.arriveSec());
        assertEquals(1, altOnly.transferCount());
    }

    private static Timetable tieTimetable(boolean includeStay) {
        List<Stop> stops = List.of(
                new Stop("A", "A", 0, 0), new Stop("B", "B", 0, 0),
                new Stop("C", "C", 0, 0), new Stop("D", "D", 0, 0));
        List<Trip> trips = includeStay
                ? List.of(new Trip("STAY", "R1", TripType.LOCAL, false),
                          new Trip("ALT1", "R2", TripType.LOCAL, false),
                          new Trip("ALT2", "R2", TripType.LOCAL, false))
                : List.of(new Trip("ALT1", "R2", TripType.LOCAL, false),
                          new Trip("ALT2", "R2", TripType.LOCAL, false));
        List<StopTime> stayTimes = List.of(
                new StopTime("STAY", 0, "A", CsvLoader.parseTime("08:00:00"), CsvLoader.parseTime("08:00:00")),
                new StopTime("STAY", 1, "B", CsvLoader.parseTime("08:10:00"), CsvLoader.parseTime("08:10:00")),
                new StopTime("STAY", 2, "D", CsvLoader.parseTime("08:20:00"), CsvLoader.parseTime("08:20:00")));
        List<StopTime> altTimes = List.of(
                new StopTime("ALT1", 0, "A", CsvLoader.parseTime("08:00:00"), CsvLoader.parseTime("08:00:00")),
                new StopTime("ALT1", 1, "C", CsvLoader.parseTime("08:05:00"), CsvLoader.parseTime("08:05:00")),
                new StopTime("ALT2", 0, "C", CsvLoader.parseTime("08:07:00"), CsvLoader.parseTime("08:07:00")),
                new StopTime("ALT2", 1, "D", CsvLoader.parseTime("08:20:00"), CsvLoader.parseTime("08:20:00")));
        List<StopTime> stopTimes = new java.util.ArrayList<>();
        if (includeStay) stopTimes.addAll(stayTimes);
        stopTimes.addAll(altTimes);
        return new Timetable(stops, trips, stopTimes,
                List.of(new Transfer("C", 60)), List.of());
    }

    @Test
    void loopDoesNotCauseInfiniteExpansion() {
        assertTimeoutPreemptively(java.time.Duration.ofSeconds(2), () -> {
            PlanResult r = planner.plan("GATE1", "LOOPSTOP", CsvLoader.parseTime("07:00:00"));
            assertEquals(Outcome.OK, r.outcome());
        });
    }

    @Test
    void midnightRolloverIsHandled() {
        PlanResult r = planner.plan("GATE1", "HOSTELA", CsvLoader.parseTime("23:30:00"));
        assertEquals(Outcome.OK, r.outcome());
        assertTrue(r.arriveSec() >= 24L * 3600);
    }

    @Test
    void walkingOnlyJourneyWorks() {
        PlanResult r = planner.plan("LIBRARY", "LABANNEX", CsvLoader.parseTime("07:00:00"));
        assertEquals(Outcome.OK, r.outcome());
        assertTrue(r.legs().stream().noneMatch(l -> l.type() == LegType.RIDE));
    }

    @Test
    void shortestRoadCanBeSlowerThanTheBus() {
        PlanResult r = planner.plan("GATE2", "LIBRARY", CsvLoader.parseTime("07:05:00"));
        assertEquals(Outcome.OK, r.outcome());
        assertTrue(r.legs().stream().anyMatch(l -> l.type() == LegType.RIDE));
        assertTrue(r.arriveSec() < CsvLoader.parseTime("07:05:00") + 1800,
                "riding should beat the 30-minute direct walk");
    }

    @Test
    void longerWalkGivesEarlierArrival() {
        PlanResult r = planner.plan("LIBRARY", "LAB2", CsvLoader.parseTime("07:00:00"));
        assertEquals(CsvLoader.parseTime("07:15:00"), r.arriveSec());
        assertEquals(LegType.WALK, r.legs().get(0).type());
    }

    @ParameterizedTest(name = "fuzz seed {0}")
    @CsvSource({"1", "2", "3", "4", "5", "6", "7", "8", "9", "10"})
    void differentialFuzzAgainstBruteForce(long seed) {
        var g = com.campus.shuttle.bench.DataGenerator.generate(seed, 8, 3, 2);
        Timetable small = new Timetable(g.stops(), g.trips(), g.stopTimes(), g.transfers(), g.footpaths());
        EarliestArrivalPlanner p = new EarliestArrivalPlanner(small);
        BruteForceReference r2 = new BruteForceReference(small);
        Random rnd = new Random(seed * 31);
        for (int q = 0; q < 20; q++) {
            String from = "S" + rnd.nextInt(8);
            String to = "S" + rnd.nextInt(8);
            if (from.equals(to)) continue;
            long depart = 6 * 3600 + rnd.nextInt(3 * 3600);
            PlanResult pr = p.plan(from, to, depart);
            OptionalLong rr = r2.earliestArrival(from, to, depart);
            assertEquals(pr.outcome() == Outcome.OK, rr.isPresent());
            if (pr.outcome() == Outcome.OK) {
                assertEquals(rr.getAsLong(), pr.arriveSec());
                assertNull(PathValidator.checkFeasible(small, pr));
            }
        }
    }
}
