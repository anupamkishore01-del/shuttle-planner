# Architecture and search diagram

## Service-day time
All times are integer **seconds since the start of the service day** (`HH:MM:SS` in CSV).
Hours may exceed 24: `24:15:00` = 87 300 s is 00:15 the next calendar morning, still part of the same service day.

## Data flow
```
data/*.csv --CsvLoader (validate, row numbers)--> Timetable (indexes)
                                                     |
 CLI plan --> EarliestArrivalPlanner (PriorityQueue) --> PlanResult --> console / JSON
                                                     ^
 tools/BruteForceReference (full scan, independent) -+-- differential tests
```

## The search
State = `(stop, trip-being-ridden | null)`. Popped state at time t expands:
```
(s, T) --ride--> (next stop of T, T)            cost: scheduled hop, no buffer
(s, T) --board-> (s, T2)  dep >= t + buffer(s)  buffer only if T != null and T2 != T
(s, *) --walk--> (s2, null)                     cost: footpath seconds, no buffer
```
- **Tie policy:** labels order by (arrival time, transfer count, insertion order), and an
  equal-time label for a known state only replaces it with strictly fewer transfers. So two
  trips reaching a stop at the same time keep the fewer-transfer journey -- staying on the
  same vehicle beats changing vehicles -- and otherwise the first label settled wins.
- **Stopping:** first pop of any state at the destination (all edge costs >= 0, so it is optimal).
- **Complexity (honest version):** S = scheduled events, F = footpaths. Each state settles once.
  Boarding finds the first usable departure by binary search, then walks the *rest* of that stop's
  sorted departure list to take the earliest departure per trip, so a pop costs O(log S + d) where d
  is the number of later departures at that stop. Worst case is therefore O(S * d_max) on top of the
  heap work; it is not strictly near-linear. A per-(stop,route) index would fix that; not done here.
  The 400-stop benchmark below (median ~15 ms) is where that cost shows.

## Campus map (approximate, drawn from the coordinates in data/stops.csv)
```
                 MIDLOOP   LOOPSTOP
                      \     /
   GATE2(N) -- ADMIN -- CSDEPT -- LAB2
      \                  |          \(walk 500s)
       \(walk 1800s)  LABANNEX      CANTEEN --- HUB --- GATE1(Main)
        \_________ LIBRARY                       |
                                          HOSTELA == HOSTELB
```
Longer-walk-is-faster route: GATE2 -> LIBRARY directly on foot is the shortest road (30 min,
arrive 07:35), but G2BUS + HUBLIB arrives 07:22 despite waits and a transfer.
