# Interview walkthroughs

## Software Developer Intern: shortest path misses a departure
GATE2->LIBRARY: the direct footpath (the shortest road) takes 1800 s and arrives 07:35. The planner
instead waits 1 min for G2BUS, rides to HUB, waits 4 min and rides HUBLIB: arrives 07:22. Distance is
not the cost; wall-clock time including schedules is. Cost: see architecture.md.

## Java Developer Intern: PriorityQueue walk-through
`EarliestArrivalPlanner.plan`: `PriorityQueue<Label>` ordered by (time, transfers, insertion
order); stale entries skipped by identity against `labelOf`; `relax` enqueues strictly better
times, or equal times with strictly fewer transfers (tie policy); predecessor chain via
`Label.prev` rebuilt in `buildResult`. Run: missed transfer (`scripts/demo.sh`), overnight
(`plan --from GATE1 --to HOSTELA --time 23:30:00`), tie (two journeys reaching the destination
at equal time: fewer transfers kept, so staying on the same vehicle wins;
`tieAtDestinationPrefersStayingOnSameVehicle` in the JUnit suite).

## Why is one best arrival per stop insufficient?
Run `plan --from GATE1 --to HOSTELA --time 07:00:00`. HOSTELRUN1 reaches HUB at 07:10. HUB needs a
120 s buffer to change vehicles, so a single "best arrival 07:10 at HUB" label would only allow
boarding at 07:12 and would miss HOSTELRUN1's own 07:10 continuation. Keeping the trip in the state
`(HUB, HOSTELRUN1)` lets the ride edge continue free; the same time reached on foot or via another
trip is a different state with different options.
