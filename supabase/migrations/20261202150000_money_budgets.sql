-- Monthly expense category budgets use the same idempotent command path as other money records.
create table public.money_budgets (
    id uuid primary key,
    user_id uuid not null references auth.users(id) on delete cascade,
    category_id uuid not null references public.money_categories(id),
    month date not null check (extract(day from month) = 1),
    limit_minor bigint not null check (limit_minor >= 0),
    revision integer not null default 1,
    updated_at timestamptz not null default now(),
    unique (user_id, category_id, month)
);
create index money_budgets_owner_month_idx on public.money_budgets(user_id, month);
alter table public.money_budgets enable row level security;
create policy money_budgets_read on public.money_budgets for select to authenticated using ((select auth.uid()) = user_id);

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
    v_day date := (p_record->>'entry_date')::date;
begin
    if v_user is null then raise exception 'Not signed in'; end if;
    if p_command_id is null or v_id is null or p_expected_revision < 0 then raise exception 'Invalid command'; end if;
    select response into v_result from public.money_applied_commands where id = p_command_id and user_id = v_user;
    if found then return v_result; end if;
    -- Advisory lock serializes duplicate requests and concurrent edits of a record.
    perform pg_advisory_xact_lock(hashtextextended(v_id::text, 0));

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
    elsif p_entity = 'operation' then
        select to_jsonb(o) into v_existing from public.money_operations o where id = v_id and user_id = v_user for update;
        if v_existing is null and p_expected_revision <> 0 then raise exception 'money_conflict'; end if;
        if v_existing is not null and (v_existing->>'revision')::integer <> p_expected_revision then raise exception 'money_conflict'; end if;
        if v_kind in ('expense', 'adjustment_out', 'transfer') and v_from is null then raise exception 'Source account required'; end if;
        if v_kind in ('income', 'refund', 'adjustment_in', 'transfer') and v_to is null then raise exception 'Destination account required'; end if;
        if v_kind = 'transfer' and v_from = v_to then raise exception 'Transfer accounts must differ'; end if;
        if v_kind in ('income', 'expense', 'refund') and v_category is null then raise exception 'Category required'; end if;
        if v_kind in ('income', 'refund', 'adjustment_in') and v_from is not null then raise exception 'Unexpected source account'; end if;
        if v_kind in ('expense', 'adjustment_out') and v_to is not null then raise exception 'Unexpected destination account'; end if;
        if v_kind in ('transfer', 'adjustment_in', 'adjustment_out') and v_category is not null then raise exception 'Unexpected category'; end if;
        if v_day > current_date then raise exception 'Future entries are not allowed'; end if;
        if v_from is not null and not exists (select 1 from public.money_accounts where id = v_from and user_id = v_user and opened_on <= v_day) then raise exception 'Invalid source account or date'; end if;
        if v_to is not null and not exists (select 1 from public.money_accounts where id = v_to and user_id = v_user and opened_on <= v_day) then raise exception 'Invalid destination account or date'; end if;
        if v_category is not null and not exists (select 1 from public.money_categories where id = v_category and user_id = v_user and kind = case when v_kind = 'income' then 'income' else 'expense' end) then raise exception 'Invalid category'; end if;
        if v_existing is null then
            insert into public.money_operations(id, user_id, kind, amount_minor, from_account_id, to_account_id, category_id, payment_method, note, entry_date)
            values (v_id, v_user, v_kind, (p_record->>'amount_minor')::bigint, v_from, v_to, v_category,
                nullif(p_record->>'payment_method', ''), coalesce(p_record->>'note', ''), v_day);
        else
            insert into public.money_operation_history(operation_id, user_id, revision, previous_record)
            values (v_id, v_user, p_expected_revision, v_existing);
            update public.money_operations set kind = v_kind, amount_minor = (p_record->>'amount_minor')::bigint,
                from_account_id = v_from, to_account_id = v_to, category_id = v_category,
                payment_method = nullif(p_record->>'payment_method', ''), note = coalesce(p_record->>'note', ''),
                entry_date = v_day, deleted_at = case when p_record->>'deleted' = 'true' then now() else null end,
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
