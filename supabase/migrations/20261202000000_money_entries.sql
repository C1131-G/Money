-- Money records use the same auth.users identities as Routine, in a separate table.
create table if not exists public.money_entries (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references auth.users(id) on delete cascade,
    amount_minor bigint not null check (amount_minor > 0),
    currency text not null default 'INR' check (currency ~ '^[A-Z]{3}$'),
    kind text not null check (kind in ('income', 'expense')),
    note text not null default '',
    entry_date date not null default current_date,
    created_at timestamptz not null default now()
);
create index if not exists money_entries_user_date_idx on public.money_entries (user_id, entry_date desc, created_at desc);
alter table public.money_entries enable row level security;
create policy "money_entries_select_own" on public.money_entries for select to authenticated using ((select auth.uid()) = user_id);
create policy "money_entries_insert_own" on public.money_entries for insert to authenticated with check ((select auth.uid()) = user_id);
create policy "money_entries_update_own" on public.money_entries for update to authenticated using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
create policy "money_entries_delete_own" on public.money_entries for delete to authenticated using ((select auth.uid()) = user_id);
