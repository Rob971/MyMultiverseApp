-- Weekly-use measurement (north star: plan the week, then shop it, every week).
-- No client SDK and no new client data: a trigger records, per household and week, WHEN the
-- meal plan and the grocery list were first and last touched. Household-level only — no user
-- ids, no payload, nothing a member typed. Read through the service role / SQL editor only.

create table public.household_week_loop (
    household_id    uuid        not null references public.households (id) on delete cascade,
    week_key        text        not null,   -- Monday date, as WeekCalendar.weekKeyFor
    plan_first_at   timestamptz,
    plan_last_at    timestamptz,
    grocery_first_at timestamptz,
    grocery_last_at timestamptz,
    primary key (household_id, week_key)
);

alter table public.household_week_loop enable row level security;
revoke all on public.household_week_loop from anon, authenticated;

-- Counts user touches only. The app's own maintenance (NutritionWeekMaintenanceRunner) also
-- writes these rows when a household merely opens the app:
--   * past-day pruning rewrites the meal plan but only shrinks the payload  -> plan counts on
--     INSERT or when the payload GROWS;
--   * grocery carry-over writes right after claiming nutrition_household_week_carry -> grocery
--     writes within 60 s of that claim are ignored, and unchanged payloads are ignored.
-- Known bias: a real edit that only shrinks the plan, or lands within 60 s of the carry claim,
-- is not counted (undercount, never overcount).
create or replace function public.record_household_week_loop()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
    if new.data_kind = 'meal_plan' then
        if tg_op = 'UPDATE' and length(new.payload) <= length(old.payload) then
            return new;
        end if;
        insert into public.household_week_loop as l (household_id, week_key, plan_first_at, plan_last_at)
        values (new.household_id, new.week_key, now(), now())
        on conflict (household_id, week_key) do update
            set plan_first_at = coalesce(l.plan_first_at, excluded.plan_first_at),
                plan_last_at  = excluded.plan_last_at;
    elsif new.data_kind = 'grocery' then
        if tg_op = 'UPDATE' and new.payload is not distinct from old.payload then
            return new;
        end if;
        if exists (
            select 1 from public.nutrition_household_week_carry c
            where c.household_id = new.household_id
              and c.week_key = new.week_key
              and c.carried_at > now() - interval '60 seconds'
        ) then
            return new;
        end if;
        insert into public.household_week_loop as l (household_id, week_key, grocery_first_at, grocery_last_at)
        values (new.household_id, new.week_key, now(), now())
        on conflict (household_id, week_key) do update
            set grocery_first_at = coalesce(l.grocery_first_at, excluded.grocery_first_at),
                grocery_last_at  = excluded.grocery_last_at;
    end if;
    return new;
end;
$$;

revoke all on function public.record_household_week_loop() from public, anon, authenticated;

create trigger nutrition_household_week_data_record_loop
    after insert or update on public.nutrition_household_week_data
    for each row execute function public.record_household_week_loop();

-- Weekly rollup. week_key is the plan week; "returned" = the same household was active the
-- following week. Service-role only (the base table is revoked; views run as owner).
create or replace view public.weekly_loop_metrics as
with w as (
    select household_id, week_key::date as wk,
           (plan_first_at is not null or grocery_first_at is not null) as active,
           (plan_first_at is not null and grocery_last_at is not null
              and grocery_last_at >= plan_first_at) as loop_complete
    from public.household_week_loop
)
select a.wk as week_start,
       count(*) filter (where a.active)                               as active_households,
       count(*) filter (where a.loop_complete)                        as loop_complete_households,
       count(*) filter (where a.active and n.household_id is not null) as returned_next_week
from w a
left join w n on n.household_id = a.household_id and n.wk = a.wk + 7 and n.active
group by a.wk
order by a.wk;

revoke all on public.weekly_loop_metrics from anon, authenticated;
