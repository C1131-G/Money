create table public.tasks (
  id uuid primary key,
  user_id uuid not null references auth.users (id) on delete cascade,
  title text not null check (char_length(btrim(title)) between 1 and 240),
  is_done boolean not null default false,
  updated_at timestamptz not null default now(),
  deleted_at timestamptz
);

create index tasks_user_updated_at_idx on public.tasks (user_id, updated_at desc);

alter table public.tasks enable row level security;

revoke all on public.tasks from anon, public;
grant select, insert, update, delete on public.tasks to authenticated;

create policy "users can read their tasks"
  on public.tasks for select to authenticated
  using ((select auth.uid()) = user_id);

create policy "users can add their tasks"
  on public.tasks for insert to authenticated
  with check ((select auth.uid()) = user_id);

create policy "users can edit their tasks"
  on public.tasks for update to authenticated
  using ((select auth.uid()) = user_id)
  with check ((select auth.uid()) = user_id);

create policy "users can remove their tasks"
  on public.tasks for delete to authenticated
  using ((select auth.uid()) = user_id);
