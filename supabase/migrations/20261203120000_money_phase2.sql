-- Cmon Phase 2 uses new money tables and extends only money_operations.
create table public.money_debts (
    id uuid primary key,
    user_id uuid not null references auth.users(id) on delete cascade,
    kind text not null check (kind in ('borrowed','lent','loan')),
    name text not null check (length(trim(name)) between 1 and 80),
    opening_minor bigint not null check (opening_minor >= 0),
    opened_on date not null,
    due_on date,
    deleted_at timestamptz,
    revision integer not null default 1,
    updated_at timestamptz not null default now()
);
create index money_debts_owner_idx on public.money_debts(user_id);
alter table public.money_debts enable row level security;
create policy money_debts_read on public.money_debts for select to authenticated using ((select auth.uid()) = user_id);
grant select on public.money_debts to authenticated;

create table public.money_cards (
    id uuid primary key,
    user_id uuid not null references auth.users(id) on delete cascade,
    name text not null check (length(trim(name)) between 1 and 80),
    opening_owed_minor bigint not null check (opening_owed_minor >= 0),
    opened_on date not null,
    statement_day integer not null check (statement_day between 1 and 31),
    due_day integer not null check (due_day between 1 and 31),
    deleted_at timestamptz,
    revision integer not null default 1,
    updated_at timestamptz not null default now()
);
create index money_cards_owner_idx on public.money_cards(user_id);
alter table public.money_cards enable row level security;
create policy money_cards_read on public.money_cards for select to authenticated using ((select auth.uid()) = user_id);
grant select on public.money_cards to authenticated;

alter table public.money_operations add column debt_id uuid references public.money_debts(id);
alter table public.money_operations add column card_id uuid references public.money_cards(id);
alter table public.money_operations drop constraint money_operations_kind_check;
alter table public.money_operations add constraint money_operations_kind_check check (kind in (
    'income','expense','refund','transfer','adjustment_in','adjustment_out',
    'borrow','lend','debt_payment','debt_collection','debt_interest_charge','debt_interest_received',
    'card_purchase','card_refund','card_payment','card_interest'));
create index money_operations_debt_idx on public.money_operations(debt_id) where debt_id is not null;
create index money_operations_card_idx on public.money_operations(card_id) where card_id is not null;

create or replace function public.money_apply_change(
    p_command_id uuid,
    p_entity text,
    p_record jsonb,
    p_expected_revision integer
) returns jsonb language plpgsql security definer set search_path = '' as $$
declare
    v_user uuid := auth.uid();
    v_id uuid := (p_record->>'id')::uuid;
    v_existing jsonb;
    v_result jsonb;
    v_kind text := p_record->>'kind';
    v_from uuid := nullif(p_record->>'from_account_id', '')::uuid;
    v_to uuid := nullif(p_record->>'to_account_id', '')::uuid;
    v_category uuid := nullif(p_record->>'category_id', '')::uuid;
    v_debt uuid := nullif(p_record->>'debt_id', '')::uuid;
    v_card uuid := nullif(p_record->>'card_id', '')::uuid;
    v_day date := (p_record->>'entry_date')::date;
begin
    if v_user is null then raise exception 'Not signed in'; end if;
    if p_command_id is null or v_id is null or p_expected_revision < 0 then raise exception 'Invalid command'; end if;
    select response into v_result from public.money_applied_commands where id = p_command_id and user_id = v_user;
    if found then return v_result; end if;
    -- Advisory lock serializes duplicate requests and concurrent edits of a record.
    perform pg_advisory_xact_lock(hashtextextended(v_id::text, 0));
    select response into v_result from public.money_applied_commands where id = p_command_id and user_id = v_user;
    if found then return v_result; end if;

    if p_entity = 'account' then
        select to_jsonb(a) into v_existing from public.money_accounts a where id = v_id and user_id = v_user for update;
        if v_existing is null then
            if p_expected_revision <> 0 then raise exception 'money_conflict'; end if;
            insert into public.money_accounts(id, user_id, name, kind, opening_balance_minor, opened_on)
            values (v_id, v_user, trim(p_record->>'name'), v_kind, (p_record->>'opening_balance_minor')::bigint, (p_record->>'opened_on')::date);
        else
            if (v_existing->>'revision')::integer <> p_expected_revision then raise exception 'money_conflict'; end if;
            if v_existing->>'kind' <> v_kind then raise exception 'Account kind cannot change'; end if;
            update public.money_accounts set name = trim(p_record->>'name'),
                archived_at = nullif(p_record->>'archived_at', '')::timestamptz,
                revision = revision + 1, updated_at = now()
            where id = v_id;
        end if;
        select to_jsonb(a) into v_result from public.money_accounts a where id = v_id;
    elsif p_entity = 'category' then
        select to_jsonb(c) into v_existing from public.money_categories c where id = v_id and user_id = v_user for update;
        if v_existing is null then
            if p_expected_revision <> 0 then raise exception 'money_conflict'; end if;
            insert into public.money_categories(id, user_id, name, kind)
            values (v_id, v_user, trim(p_record->>'name'), v_kind);
        else
            if (v_existing->>'revision')::integer <> p_expected_revision then raise exception 'money_conflict'; end if;
            if v_existing->>'kind' <> v_kind then raise exception 'Category kind cannot change'; end if;
            update public.money_categories set name = trim(p_record->>'name'),
                archived_at = nullif(p_record->>'archived_at', '')::timestamptz,
                revision = revision + 1, updated_at = now()
            where id = v_id;
        end if;
        select to_jsonb(c) into v_result from public.money_categories c where id = v_id;
    elsif p_entity = 'budget' then
        select to_jsonb(b) into v_existing from public.money_budgets b where id = v_id and user_id = v_user for update;
        if v_existing is null then
            if p_expected_revision <> 0 then raise exception 'money_conflict'; end if;
            if not exists (select 1 from public.money_categories where id = (p_record->>'category_id')::uuid and user_id = v_user and kind = 'expense') then raise exception 'Invalid budget category'; end if;
            insert into public.money_budgets(id, user_id, category_id, month, limit_minor)
            values (v_id, v_user, (p_record->>'category_id')::uuid, ((p_record->>'month') || '-01')::date, (p_record->>'limit_minor')::bigint);
        else
            if (v_existing->>'revision')::integer <> p_expected_revision then raise exception 'money_conflict'; end if;
            if v_existing->>'category_id' <> p_record->>'category_id' or left(v_existing->>'month', 7) <> p_record->>'month' then raise exception 'Budget scope cannot change'; end if;
            update public.money_budgets set limit_minor = (p_record->>'limit_minor')::bigint,
                revision = revision + 1, updated_at = now() where id = v_id;
        end if;
        select to_jsonb(b) into v_result from public.money_budgets b where id = v_id;
    elsif p_entity = 'debt' then
        select to_jsonb(d) into v_existing from public.money_debts d where id = v_id and user_id = v_user for update;
        if v_existing is null then
            if p_expected_revision <> 0 then raise exception 'money_conflict'; end if;
            insert into public.money_debts(id, user_id, kind, name, opening_minor, opened_on, due_on)
            values (v_id, v_user, v_kind, trim(p_record->>'name'), (p_record->>'opening_minor')::bigint,
                (p_record->>'opened_on')::date, nullif(p_record->>'due_on', '')::date);
        else
            if (v_existing->>'revision')::integer <> p_expected_revision then raise exception 'money_conflict'; end if;
            if v_existing->>'kind' <> v_kind then raise exception 'Debt type cannot change'; end if;
            if p_record->>'deleted' = 'true' and exists (select 1 from public.money_operations where debt_id = v_id and deleted_at is null) then raise exception 'money_conflict: debt has entries'; end if;
            update public.money_debts set name = trim(p_record->>'name'), opening_minor = (p_record->>'opening_minor')::bigint, due_on = nullif(p_record->>'due_on', '')::date,
                deleted_at = case when p_record->>'deleted' = 'true' then now() else null end,
                revision = revision + 1, updated_at = now() where id = v_id;
        end if;
        select to_jsonb(d) into v_result from public.money_debts d where id = v_id;
    elsif p_entity = 'card' then
        select to_jsonb(c) into v_existing from public.money_cards c where id = v_id and user_id = v_user for update;
        if v_existing is null then
            if p_expected_revision <> 0 then raise exception 'money_conflict'; end if;
            insert into public.money_cards(id, user_id, name, opening_owed_minor, opened_on, statement_day, due_day)
            values (v_id, v_user, trim(p_record->>'name'), (p_record->>'opening_owed_minor')::bigint,
                (p_record->>'opened_on')::date, (p_record->>'statement_day')::integer, (p_record->>'due_day')::integer);
        else
            if (v_existing->>'revision')::integer <> p_expected_revision then raise exception 'money_conflict'; end if;
            if p_record->>'deleted' = 'true' and exists (select 1 from public.money_operations where card_id = v_id and deleted_at is null) then raise exception 'money_conflict: card has entries'; end if;
            update public.money_cards set name = trim(p_record->>'name'), opening_owed_minor = (p_record->>'opening_owed_minor')::bigint, statement_day = (p_record->>'statement_day')::integer,
                deleted_at = case when p_record->>'deleted' = 'true' then now() else null end,
                due_day = (p_record->>'due_day')::integer, revision = revision + 1, updated_at = now() where id = v_id;
        end if;
        select to_jsonb(c) into v_result from public.money_cards c where id = v_id;
    elsif p_entity = 'operation' then
        select to_jsonb(o) into v_existing from public.money_operations o where id = v_id and user_id = v_user for update;
        if v_existing is null and p_expected_revision <> 0 then raise exception 'money_conflict'; end if;
        if v_existing is not null and (v_existing->>'revision')::integer <> p_expected_revision then raise exception 'money_conflict'; end if;
        if (v_from is not null) <> (v_kind in ('expense','adjustment_out','transfer','lend','debt_payment','card_payment')) then raise exception 'Invalid source account'; end if;
        if (v_to is not null) <> (v_kind in ('income','refund','adjustment_in','transfer','borrow','debt_collection','debt_interest_received')) then raise exception 'Invalid destination account'; end if;
        if v_from is not null and v_from = v_to then raise exception 'Transfer accounts must differ'; end if;
        if (v_category is not null) <> (v_kind in ('income','expense','refund','card_purchase','card_refund','card_interest','debt_interest_charge','debt_interest_received')) then raise exception 'Invalid category'; end if;
        if (v_debt is not null) <> (v_kind in ('borrow','lend','debt_payment','debt_collection','debt_interest_charge','debt_interest_received')) then raise exception 'Invalid debt link'; end if;
        if (v_card is not null) <> (v_kind in ('card_purchase','card_refund','card_payment','card_interest')) then raise exception 'Invalid card link'; end if;
        if v_day > current_date then raise exception 'Future entries are not allowed'; end if;
        if v_from is not null and not exists (select 1 from public.money_accounts where id = v_from and user_id = v_user and opened_on <= v_day) then raise exception 'Invalid source account or date'; end if;
        if v_to is not null and not exists (select 1 from public.money_accounts where id = v_to and user_id = v_user and opened_on <= v_day) then raise exception 'Invalid destination account or date'; end if;
        if v_category is not null and not exists (select 1 from public.money_categories where id = v_category and user_id = v_user and kind = case when v_kind in ('income','debt_interest_received') then 'income' else 'expense' end) then raise exception 'Invalid category'; end if;
        if v_debt is not null and not exists (select 1 from public.money_debts where id = v_debt and user_id = v_user and opened_on <= v_day and deleted_at is null and
            ((v_kind in ('lend','debt_collection','debt_interest_received') and kind = 'lent') or
             (v_kind in ('borrow','debt_payment','debt_interest_charge') and kind in ('borrowed','loan')))) then raise exception 'Invalid debt or date'; end if;
        if v_card is not null and not exists (select 1 from public.money_cards where id = v_card and user_id = v_user and opened_on <= v_day and deleted_at is null) then raise exception 'Invalid card or date'; end if;
        if v_existing is null then
            insert into public.money_operations(id, user_id, kind, amount_minor, from_account_id, to_account_id, category_id, payment_method, note, entry_date, debt_id, card_id)
            values (v_id, v_user, v_kind, (p_record->>'amount_minor')::bigint, v_from, v_to, v_category,
                nullif(p_record->>'payment_method', ''), coalesce(p_record->>'note', ''), v_day, v_debt, v_card);
        else
            insert into public.money_operation_history(operation_id, user_id, revision, previous_record)
            values (v_id, v_user, p_expected_revision, v_existing);
            update public.money_operations set kind = v_kind, amount_minor = (p_record->>'amount_minor')::bigint,
                from_account_id = v_from, to_account_id = v_to, category_id = v_category,
                payment_method = nullif(p_record->>'payment_method', ''), note = coalesce(p_record->>'note', ''),
                entry_date = v_day, debt_id = v_debt, card_id = v_card, deleted_at = case when p_record->>'deleted' = 'true' then now() else null end,
                revision = revision + 1, updated_at = now()
            where id = v_id;
        end if;
        select to_jsonb(o) into v_result from public.money_operations o where id = v_id;
    else
        raise exception 'Unknown money entity';
    end if;
    insert into public.money_applied_commands(id, user_id, entity, record_id, response)
    values (p_command_id, v_user, p_entity, v_id, v_result);
    return v_result;
end;
$$;
