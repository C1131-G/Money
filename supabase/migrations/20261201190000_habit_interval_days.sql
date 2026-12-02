-- Habits can repeat every N days (a haircut every 15 days). Null repeats on the days in days_mask.
alter table public.habits
  add column if not exists interval_days integer
    check (interval_days is null or interval_days between 2 and 365);
