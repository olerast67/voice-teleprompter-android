# Tracker simulation metrics

Baseline measured on 2026-12-09 from `main` at `aad17ee` (`./gradlew testDebugUnitTest`). Simulated input only, no voice recordings. Re-running the unit tests prints the table from `TrackerMetricsReportTest` and writes it to `app/build/reports/tracker-metrics.md`.

| Suite | Off-track segments | Skip catch-up (words) | Return catch-up (words) | Recovery after off-track (words) | Wrong jumps | Neighbouring line (words) |
|---|---|---|---|---|---:|---|
| RU (noise) | 17/1200 (1.42%) | 4.53 (1/190 missed) | 3.49 (0/177 missed) | 2.21 (0/14 missed), 3 at end | 0 | 2.52 (0/239 missed) |
| EN (noise) | 23/1200 (1.92%) | 4.77 (5/190 missed) | 3.43 (3/177 missed) | 2.35 (0/20 missed), 3 at end | 0 | 2.63 (0/253 missed) |
| EN (clean) | 0/1200 (0.00%) | 4.27 (0/190 missed) | 3.08 (0/177 missed) | - | 0 | 2.63 (0/253 missed) |
| EN (harsh noise) | 69/1200 (5.75%) | 4.80 (15/213 missed) | 3.72 (1/174 missed) | 2.87 (1/54 missed), 13 at end | 17 | 2.63 (0/253 missed) |
| EN digits (noise) | 24/1200 (2.00%) | 4.79 (5/190 missed) | 3.43 (3/177 missed) | 2.48 (0/21 missed), 3 at end | 0 | 2.68 (0/262 missed) |
| EN digits (clean) | 0/1200 (0.00%) | 4.28 (0/190 missed) | 3.08 (0/177 missed) | - | 0 | 2.68 (0/262 missed) |
| AR Egyptian (noise) | 18/1200 (1.50%) | 4.40 (2/190 missed) | 3.28 (0/177 missed) | 2.40 (0/15 missed), 3 at end | 1 | 2.27 (0/252 missed) |

## What the columns measure

Each row summarizes `TrackerSimulation` in `app/src/test/java/com/olerast/suflyor/TrackerStressTest.kt`: 200 simulated sessions of 6 eight-word segments (`Random(42)`) for the session columns, and 300 jump trials (`Random(7)`) for the neighbouring-line column. The table covers the languages that currently have stress suites (`RU`, `EN`, `EN digits` and Egyptian `AR`).

- **On track:** `abs(tracker.position - expected) <= 1` in spoken script words (the same tolerance used by `TrackerSimulation.offTrack`).
- **Off-track segments:** segments ending off track out of 1,200 checked segments.
- **Skip catch-up / Return catch-up:** mean spoken script words (1 to 8) until the tracker first returns on track after an actual skip forward or return backward that began off track. Jumps removed by clamping to the script boundaries are excluded. `missed` counts jumps that did not land on track within the 8-word segment.
- **Recovery after off-track:** mean spoken script words across subsequent segments of the same session from the end of an off-track segment until the tracker is back on track. Consecutive off-track segments count as one run. `missed` counts runs still off track at the end of the session; `at end` counts runs that started on the sixth (final) segment, where no following words remain.
- **Wrong jumps:** updates (including off-script talk) where the tracker was on track beforehand, changed position, and landed more than one spoken word away from the expected position.
- **Neighbouring line:** mean spoken words (1 to 6) to hit the exact offset when starting a clean line up to two lines above or below, with attempts not found within 6 words listed as `missed`.

`EN (harsh noise)` draws extra random numbers when expanding contractions and inserting fillers, so its sampled skip and return totals (213 and 174) differ from the other suites (190 and 177).
