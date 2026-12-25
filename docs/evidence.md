# Evidence

Verification run: 2026-12-26, Linux amd64, Eclipse Temurin OpenJDK 21.0.13.1,
Apache Maven 3.9.6 (via `./mvnw`, wrapper 3.2.0). The code has zero runtime
dependencies; JUnit 5.10.2 is test-only.

Note on how Maven ran here: the verification VM blocks direct TCP from Java,
so Maven could not download from Maven Central itself. The exact plugin and
JUnit artifacts were fetched from Maven Central with `curl` into the local
Maven repository first, and the build then ran as `./mvnw -o verify`
(offline). On a normal machine with internet access, plain `./mvnw verify`
downloads everything itself; that exact online-from-empty-cache path was
**not run** here.

Bugs found and fixed during this verification (all three would have failed
on a normal machine too):

1. `mvnw` / `mvnw.cmd` did not pass `-Dmaven.multiModuleProjectDirectory`,
   so Maven's launcher refused to start. Fixed in both scripts.
2. `pom.xml` contained `--` inside an XML comment, making the POM
   unparseable. Fixed.
3. Tie policy: labels were ordered by arrival time only, so of two journeys
   arriving at the same time the planner could keep the one with a transfer
   over staying on the same vehicle (the new tie test fails on the old code:
   expected 0 transfers, got 1). Labels now order by
   (time, transfers, insertion order); see `docs/architecture.md`.

| Claim | Input | Command | Expected | Observed |
|---|---|---|---|---|
| Maven build + JUnit suite | whole project | `./mvnw -o verify` (see note above) | BUILD SUCCESS, all tests pass | BUILD SUCCESS; Tests run: 27, Failures: 0, Errors: 0, Skipped: 0 (EarliestArrivalPlannerTest 24 incl. 10 fuzz seeds, CsvLoaderTest 3) |
| Offline harness | data/*.csv | `java -cp target/classes com.campus.shuttle.tools.OfflineHarness data` | 16 passed | `16 passed, 0 failed.` |
| Demo | GATE1->CANTEEN 09:00 | `./scripts/demo.sh` | arrive 09:25:00 | `Arrive  : 09:25:00`, 1 transfer, via HUBCANT_OK |
| Tie policy | synthetic A/B/C/D timetable in the test | JUnit `tieAtDestinationPrefersStayingOnSameVehicle` | equal 08:20 arrival keeps 0-transfer STAY journey; ALT-only variant also arrives 08:20 with 1 transfer | PASS (and FAIL on pre-fix planner, as expected) |
| Timetable validates | data/*.csv | `java -cp target/classes com.campus.shuttle.cli.Main validate` | OK | `OK: 14 stops, 14 trips, 40 scheduled stop-time events. Timetable is valid.` |
| Bad data rejected with row numbers | corrupted copy (unknown stop, negative walk, duplicate stop id) | OfflineHarness test "malformed data" + CsvLoaderTest | >=3 errors with `row N` | PASS |
| Tight transfer rejected | GATE1->CANTEEN 09:00 (HUBCANT_TIGHT leaves 09:11, buffer 120 s after 09:10 arrival) | `scripts/demo.sh` | uses HUBCANT_OK 09:13, arrive 09:25 | arrive 09:25, 1 transfer |
| Exact boundary accepted | GATE1->LAB2 09:08 | plan | EXP3 at 09:12 (=09:10+120) | arrive 09:25 via EXP3 |
| Late express overtakes | GATE1->LAB2 08:00 | plan | EXP1 (dep 08:05) beats LOCAL1 (dep 08:00, arr 08:40) | arrive 08:25 |
| Same vehicle, no buffer | GATE1->HOSTELA 07:00 | plan | 0 transfers though HUB buffer is 120 s | arrive 07:20, 0 transfers |
| Overnight | GATE1->HOSTELA 23:30 | plan | arrival > 24:00:00 | `24:15:00` |
| Explicit outcomes | NOPE / same stop / ISOLATED / 23:59 | plan | UNKNOWN_STOP / SAME_ORIGIN_DESTINATION / UNREACHABLE / MISSED_FINAL_DEPARTURE | all four observed |
| Shortest road slower | GATE2->LIBRARY 07:05 (direct walk 1800 s -> 07:35) | plan | ride arrives earlier | 07:22 |
| Longer walk earlier | LIBRARY->LAB2 07:00 | plan | walk 300 s to LABANNEX, catch 07:10 bus | arrive 07:15 (waiting for LIBLAB: 07:58) |
| Differential test | 15 seeds x 20 queries, 8-stop random networks (harness); 10 seeds x 20 (JUnit) | OfflineHarness + `./mvnw -o verify` | planner == independent full-scan reference; every path feasible, legs sum to arrival | PASS in both |
| Executable JAR (Maven shade) | - | `java -jar target/shuttle-planner.jar plan --from GATE1 --to CANTEEN --time 09:00:00` | runs, arrive 09:25:00 | `Arrive  : 09:25:00`, 1 transfer |
| CI steps, local equivalent | .github/workflows/ci.yml steps run by hand: compile+validate, verify, package+jar demo, benchmark | see commands above | all exit 0 | all exit 0; workflow YAML parses; GitHub Actions itself **not run** |

## Benchmark (simulated data, seed 42)
`java -cp target/classes com.campus.shuttle.bench.Benchmark` — Temurin
21.0.13.1, Linux amd64, 50 warm-up + 300 timed random queries per size;
network build time reported separately from query time (CSV parsing itself
is not in this benchmark). Run 2026-12-26 during verification.

| stops | stop_times | build ms | median query | p95 query |
|---|---|---|---|---|
| 20 | 200 | 58 | 38.2 us | 987.1 us |
| 100 | 5 000 | 11 | 112.1 us | 5.3 ms |
| 400 | 80 000 | 179 | 18.6 ms | 155.9 ms |

One run on one machine; synthetic random networks, not real campus data. No general performance claim.

## Not run
- **GitHub Actions workflow**: not run (no push was made). The YAML was
  parsed and each step's command was run locally with exit 0 (see table).
  The workflow uses the runner's `mvn`, so it does not exercise `mvnw`.
- **Windows scripts**: `mvnw.cmd` and `scripts/demo.ps1` were reviewed and
  `mvnw.cmd` was fixed the same way as `mvnw`, but neither was run (no
  Windows machine here) — **not run**.
- **Online `./mvnw verify` from an empty local repository**: not run here
  for the VM reason above; the offline build used the same artifacts from
  Maven Central.
- Formatting: no formatter configured or run.
- No UI exists, so no screenshots.
