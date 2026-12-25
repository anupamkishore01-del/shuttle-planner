package com.campus.shuttle.bench;

import com.campus.shuttle.algo.EarliestArrivalPlanner;
import com.campus.shuttle.algo.PlanResult;
import com.campus.shuttle.model.Timetable;

import java.util.*;

/**
 * Seeded, repeatable micro-benchmark over three network sizes. Separates
 * timetable construction (parsing-equivalent) from query time, warms up the
 * JVM before measuring, and reports median and p95. These are *indicative*
 * numbers for this machine and JVM only -- see docs/evidence.md -- not a
 * universal performance claim about the algorithm.
 */
public final class Benchmark {

    private static final long SEED = 42L;

    public static void main(String[] args) {
        System.out.println("java.version=" + System.getProperty("java.version")
                + " os=" + System.getProperty("os.name") + " arch=" + System.getProperty("os.arch"));
        int[] sizes = {20, 100, 400};
        for (int size : sizes) runSize(size);
    }

    private static void runSize(int stopCount) {
        long t0 = System.nanoTime();
        DataGenerator.Generated g = DataGenerator.generate(SEED, stopCount, 20, Math.max(2, stopCount / 10));
        Timetable tt = new Timetable(g.stops(), g.trips(), g.stopTimes(), g.transfers(), g.footpaths());
        long buildMs = (System.nanoTime() - t0) / 1_000_000;

        EarliestArrivalPlanner planner = new EarliestArrivalPlanner(tt);
        Random rnd = new Random(SEED + stopCount);
        int queryCount = 300;
        int warmup = 50;
        List<Long> timesNs = new ArrayList<>();

        for (int i = 0; i < warmup + queryCount; i++) {
            String from = "S" + rnd.nextInt(stopCount);
            String to = "S" + rnd.nextInt(stopCount);
            long depart = 6 * 3600 + rnd.nextInt(6 * 3600);
            long qs = System.nanoTime();
            PlanResult r = planner.plan(from, to, depart);
            long qe = System.nanoTime();
            if (i >= warmup) timesNs.add(qe - qs);
        }
        Collections.sort(timesNs);
        double medianUs = timesNs.get(timesNs.size() / 2) / 1000.0;
        double p95Us = timesNs.get((int) (timesNs.size() * 0.95)) / 1000.0;

        System.out.printf("stops=%-4d trips=%-5d stopTimes=%-6d buildMs=%-5d queries=%d medianUs=%.1f p95Us=%.1f%n",
                stopCount, tt.tripCount(), tt.stopTimeCount(), buildMs, queryCount, medianUs, p95Us);
    }
}
