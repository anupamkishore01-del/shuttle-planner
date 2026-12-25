# Campus Shuttle Planner

Time-dependent earliest-arrival journey planner (Java 21, no runtime dependencies) for a fictional
engineering college: two gates, hostels, labs, a canteen. The focus is the algorithm and its
correctness, checked against an independent reference.

## Worked example
```
> plan --from GATE1 --to CANTEEN --time 09:00:00
Arrive 09:25:00, 1 transfer
  WAIT GATE1 09:00 -> 09:08 | RIDE LOCAL2 GATE1->HUB 09:08 -> 09:10
  WAIT HUB   09:10 -> 09:13 | RIDE HUBCANT_OK HUB->CANTEEN 09:13 -> 09:25
```
A bus leaves HUB at 09:11, but HUB needs a 120 s changeover (09:10 + 120 s = 09:12), so it is rejected.

## Run
- One command (Linux/macOS): `./scripts/demo.sh`
- Windows PowerShell (paths with spaces ok): `powershell -File .\scripts\demo.ps1`
- Maven (needs internet): `./mvnw verify`, then `java -jar target/shuttle-planner.jar plan --from GATE1 --to CANTEEN --time 09:00:00 --format json`
- Commands: `validate [--data DIR]`, `plan --from S --to S --time HH:MM:SS [--format text|json]`
- Offline tests: `java -cp target/classes com.campus.shuttle.tools.OfflineHarness data`
- Benchmark: `java -cp target/classes com.campus.shuttle.bench.Benchmark`

## Design
State = (stop, trip being ridden). Details, tie policy, stopping rule and honest complexity: `docs/architecture.md`. Data in `data/*.csv`, times in seconds since service-day start (24:15:00 is valid).
Evidence and what was/was not run: `docs/evidence.md`. Interview notes: `docs/interview.md`.

## Known limitations
- Earliest arrival only (no fewest-transfers trade-off beyond the arrival-time tie policy); single service day; no calendar/exceptions.
- Boarding scans later departures at a stop, so large dense stops are slower than the ideal bound.
- Transfer buffer is per stop; first boarding and footpaths have no buffer by design.
