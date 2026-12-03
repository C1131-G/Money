-- "Delete all Cmon data": removes only the caller's money_* rows. The sign-in account,
-- the Task and Reminder tables, and every other user's rows are left untouched.
-- Receipt files live in Storage and are removed by the app before it calls this.

-- Remembers when a user last deleted everything, so their other phones clear their
-- local copy instead of showing, or uploading again, what was deleted.
create table public.money_data_resets (
    user_id uuid primary key references auth.users(id) on delete cascade,
    reset_at timestamptz not null
);
alter table public.money_data_resets enable row level security;
create policy money_data_resets_read on public.money_data_resets for select to authenticated using ((select auth.uid()) = user_id);
revoke all on public.money_data_resets from anon, authenticated;
grant select on public.money_data_resets to authenticated;

create function public.money_delete_my_data()
returns timestamptz language plpgsql security definer set search_path = '' as $$
declare
    v_user uuid := auth.uid();
    v_now timestamptz := clock_timestamp();
begin
    if v_user is null then raise exception 'Not signed in'; end if;
    -- Children before parents, to satisfy foreign keys.
    delete from public.money_savings_events where user_id = v_user;
    delete from public.money_recurring_decisions where user_id = v_user;
    delete from public.money_recurring_templates where user_id = v_user;
    delete from public.money_savings_goals where user_id = v_user;
    delete from public.money_receipts where user_id = v_user;
    delete from public.money_operation_history where user_id = v_user;
    delete from public.money_operations where user_id = v_user;
    delete from public.money_budgets where user_id = v_user;
    delete from public.money_cards where user_id = v_user;
    delete from public.money_debts where user_id = v_user;
    delete from public.money_categories where user_id = v_user;
    delete from public.money_accounts where user_id = v_user;
    delete from public.money_applied_commands where user_id = v_user;
    delete from public.money_entries where user_id = v_user;
    insert into public.money_data_resets (user_id, reset_at) values (v_user, v_now)
    on conflict (user_id) do update set reset_at = excluded.reset_at;
    return v_now;
end;
$$;
revoke all on function public.money_delete_my_data() from public, anon;
grant execute on function public.money_delete_my_data() to authenticated;
