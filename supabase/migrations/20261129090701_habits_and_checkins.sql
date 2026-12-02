create table public.habits (
  id uuid primary key,
  user_id uuid not null references auth.users (id) on delete cascade,
  title text not null check (char_length(btrim(title)) between 1 and 120),
  kind text not null check (kind in ('build', 'quit')),
  cue text not null default '' check (char_length(cue) <= 240),
  days_mask integer not null default 127 check (days_mask between 1 and 127),
  start_date date not null,
  archived_at timestamptz,
  updated_at timestamptz not null default now(),
  unique (id, user_id)
);

create index habits_user_updated_at_idx on public.habits (user_id, updated_at desc);

create table public.habit_checkins (
  id uuid primary key,
  user_id uuid not null references auth.users (id) on delete cascade,
  habit_id uuid not null,
  checkin_date date not null,
  succeeded boolean not null,
  note text not null default '' check (char_length(note) <= 1000),
  updated_at timestamptz not null default now(),
  unique (user_id, habit_id, checkin_date),
  foreign key (habit_id, user_id) references public.habits (id, user_id) on delete cascade
);

create index habit_checkins_user_date_idx on public.habit_checkins (user_id, checkin_date desc);

alter table public.habits enable row level security;
alter table public.habit_checkins enable row level security;
revoke all on public.habits, public.habit_checkins from anon, public;
grant select, insert, update on public.habits, public.habit_checkins to authenticated;

create policy "users can read their habits" on public.habits
  for select to authenticated using ((select auth.uid()) = user_id);
create policy "users can add their habits" on public.habits
  for insert to authenticated with check ((select auth.uid()) = user_id);
create policy "users can edit their habits" on public.habits
  for update to authenticated using ((select auth.uid()) = user_id)
  with check ((select auth.uid()) = user_id);

create policy "users can read their checkins" on public.habit_checkins
  for select to authenticated using ((select auth.uid()) = user_id);
create policy "users can add their checkins" on public.habit_checkins
  for insert to authenticated with check ((select auth.uid()) = user_id);
create policy "users can edit their checkins" on public.habit_checkins
  for update to authenticated using ((select auth.uid()) = user_id)
  with check ((select auth.uid()) = user_id);
