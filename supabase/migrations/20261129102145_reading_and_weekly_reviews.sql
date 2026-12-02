create table public.books (
  id uuid primary key,
  user_id uuid not null references auth.users (id) on delete cascade,
  title text not null check (char_length(btrim(title)) between 1 and 200),
  author text not null default '' check (char_length(author) <= 160),
  total_pages integer check (total_pages > 0),
  status text not null default 'reading' check (status in ('reading', 'paused', 'finished')),
  updated_at timestamptz not null default now(),
  unique (id, user_id)
);

create table public.reading_entries (
  id uuid primary key,
  user_id uuid not null references auth.users (id) on delete cascade,
  book_id uuid not null,
  entry_date date not null,
  pages_read integer not null check (pages_read between 1 and 10000),
  learned text not null default '' check (char_length(learned) <= 2000),
  updated_at timestamptz not null default now(),
  unique (user_id, book_id, entry_date),
  foreign key (book_id, user_id) references public.books (id, user_id) on delete cascade
);

create index reading_entries_user_date_idx on public.reading_entries (user_id, entry_date desc);

create table public.weekly_reviews (
  id uuid primary key,
  user_id uuid not null references auth.users (id) on delete cascade,
  week_start date not null check (extract(isodow from week_start) = 1),
  worked text not null default '' check (char_length(worked) <= 2000),
  adjust text not null default '' check (char_length(adjust) <= 2000),
  updated_at timestamptz not null default now(),
  unique (user_id, week_start)
);

alter table public.books enable row level security;
alter table public.reading_entries enable row level security;
alter table public.weekly_reviews enable row level security;
revoke all on public.books, public.reading_entries, public.weekly_reviews from anon, public;
grant select, insert, update on public.books, public.reading_entries, public.weekly_reviews to authenticated;

create policy "users can read their books" on public.books
  for select to authenticated using ((select auth.uid()) = user_id);
create policy "users can add their books" on public.books
  for insert to authenticated with check ((select auth.uid()) = user_id);
create policy "users can edit their books" on public.books
  for update to authenticated using ((select auth.uid()) = user_id)
  with check ((select auth.uid()) = user_id);

create policy "users can read their reading" on public.reading_entries
  for select to authenticated using ((select auth.uid()) = user_id);
create policy "users can add their reading" on public.reading_entries
  for insert to authenticated with check ((select auth.uid()) = user_id);
create policy "users can edit their reading" on public.reading_entries
  for update to authenticated using ((select auth.uid()) = user_id)
  with check ((select auth.uid()) = user_id);

create policy "users can read their weekly reviews" on public.weekly_reviews
  for select to authenticated using ((select auth.uid()) = user_id);
create policy "users can add their weekly reviews" on public.weekly_reviews
  for insert to authenticated with check ((select auth.uid()) = user_id);
create policy "users can edit their weekly reviews" on public.weekly_reviews
  for update to authenticated using ((select auth.uid()) = user_id)
  with check ((select auth.uid()) = user_id);
