-- Server-controlled minimum app version. The app reads this row on launch and blocks use
-- below it (forced update). Readable by anyone (the check runs before sign-in); there is no
-- insert/update policy, so only the service role / SQL editor can change it:
--   update public.app_update_policy set min_version = '1.6.15', updated_at = now();
-- A malformed value or an unreachable server never blocks the app (fail open).

create table public.app_update_policy (
    id          boolean     primary key default true check (id),  -- single row
    min_version text        not null default '0.0.0'
                            check (min_version ~ '^[0-9]+\.[0-9]+\.[0-9]+$'),
    updated_at  timestamptz not null default now()
);

insert into public.app_update_policy (id, min_version) values (true, '0.0.0');

alter table public.app_update_policy enable row level security;

create policy app_update_policy_read on public.app_update_policy
    for select to anon, authenticated
    using (true);
