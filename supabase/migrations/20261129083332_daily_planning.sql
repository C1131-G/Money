alter table public.tasks
  add column planned_date date,
  add column due_time time without time zone,
  add column frequency text not null default 'once'
    check (frequency in ('once', 'daily', 'weekdays', 'weekly')),
  add column series_id uuid,
  add column incomplete_reason text
    check (char_length(incomplete_reason) <= 240),
  add column review_note text
    check (char_length(review_note) <= 2000);

update public.tasks set planned_date = current_date where planned_date is null;
alter table public.tasks alter column planned_date set not null;

create index tasks_user_planned_date_idx on public.tasks (user_id, planned_date);
create unique index tasks_series_day_idx on public.tasks (user_id, series_id, planned_date)
  where series_id is not null and planned_date is not null and deleted_at is null;

create table public.daily_reviews (
  id uuid primary key,
  user_id uuid not null references auth.users (id) on delete cascade,
  review_date date not null,
  note text not null default '' check (char_length(note) <= 2000),
  updated_at timestamptz not null default now(),
  unique (user_id, review_date)
);

alter table public.daily_reviews enable row level security;
revoke all on public.daily_reviews from anon, public;
grant select, insert, update on public.daily_reviews to authenticated;

create policy "users can read their reviews" on public.daily_reviews
  for select to authenticated using ((select auth.uid()) = user_id);
create policy "users can add their reviews" on public.daily_reviews
  for insert to authenticated with check ((select auth.uid()) = user_id);
create policy "users can edit their reviews" on public.daily_reviews
  for update to authenticated using ((select auth.uid()) = user_id)
  with check ((select auth.uid()) = user_id);
