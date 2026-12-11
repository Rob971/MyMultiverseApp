# Weekly-use measurement (draft)

**Metric — Weekly Loop Households (WLH):** households whose meal plan AND grocery list were both
touched in the same plan week, grocery last touch >= plan first touch (`loop_complete_households`).
**Retention:** `returned_next_week / active_households` from `weekly_loop_metrics`
(active = any plan or grocery touch that week). Target and cohorts to be set after 4 weeks of baseline.

**How:** trigger on `nutrition_household_week_data` fills `household_week_loop`
(first/last timestamps per kind). No SDK, no client change, no event stream, no user ids.

**Maintenance writes are excluded** (app opens trigger carry-over and past-day pruning): plan counts on insert or payload growth; grocery ignores unchanged payloads and writes within 60 s of the week-carry claim.

**Limits (honest):** real edits that only shrink the plan or land within 60 s of the carry claim are missed (undercount); measures households, not individuals; a household that only views never counts;
timestamps are server-time UTC, so "Sunday plan" is not distinguished from "Monday plan"; history
starts at deploy (no backfill — `nutrition_household_week_data` keeps only the latest edit per week/kind).

**Privacy impact:** derived from data already processed under "Household data … timestamps".
Privacy policy needs one line in section 2 or 3 (see website PR) — no new processor, no consent change.
Read access: service role only.
