-- Deleting accounts, categories, budgets, recurring items and savings goals. A delete only
-- marks the row, so it reaches the user's other phones and old entries keep their names.
alter table public.money_accounts add column deleted_at timestamptz;
alter table public.money_categories add column deleted_at timestamptz;
alter table public.money_budgets add column deleted_at timestamptz;
alter table public.money_recurring_templates add column deleted_at timestamptz;
alter table public.money_savings_goals add column deleted_at timestamptz;

-- A deleted account or category stays archived, even if an older app tries to restore it.
create function public.money_keep_deleted_archived() returns trigger language plpgsql set search_path = '' as $$
begin
    if new.deleted_at is not null then new.archived_at := coalesce(new.archived_at, new.deleted_at); end if;
    return new;
end;
$$;
create trigger money_account_keep_deleted before update on public.money_accounts
for each row execute function public.money_keep_deleted_archived();
create trigger money_category_keep_deleted before update on public.money_categories
for each row execute function public.money_keep_deleted_archived();

-- The same for recurring items and goals, which use a flag instead of a date.
create function public.money_keep_deleted_flagged() returns trigger language plpgsql set search_path = '' as $$
begin
    if new.deleted_at is not null then new.archived := true; end if;
    return new;
end;
$$;
create trigger money_template_keep_deleted before update on public.money_recurring_templates
for each row execute function public.money_keep_deleted_flagged();
create trigger money_goal_keep_deleted before update on public.money_savings_goals
for each row execute function public.money_keep_deleted_flagged();

-- Setting a limit again brings a removed budget back.
create function public.money_revive_budget() returns trigger language plpgsql set search_path = '' as $$
begin
    new.deleted_at := null;
    return new;
end;
$$;
create trigger money_budget_revive before update of limit_minor on public.money_budgets
for each row execute function public.money_revive_budget();

create function public.money_delete_record(
    p_command_id uuid,
    p_entity text,
    p_record jsonb,
    p_expected_revision integer
) returns jsonb language plpgsql security definer set search_path = '' as $$
declare
    v_user uuid := auth.uid();
    v_id uuid := (p_record->>'id')::uuid;
    v_table text;
    v_revision integer;
    v_result jsonb;
begin
    if v_user is null then raise exception 'Not signed in'; end if;
    if p_command_id is null or v_id is null or p_expected_revision < 0 then raise exception 'Invalid command'; end if;
    v_table := case p_entity
        when 'account' then 'money_accounts'
        when 'category' then 'money_categories'
        when 'budget' then 'money_budgets'
        when 'recurring_template' then 'money_recurring_templates'
        when 'savings_goal' then 'money_savings_goals'
    end;
    if v_table is null then raise exception 'Unknown money entity'; end if;
    select response into v_result from public.money_applied_commands where id = p_command_id and user_id = v_user;
    if found then return v_result; end if;
    perform pg_advisory_xact_lock(hashtextextended(v_id::text, 0));
    select response into v_result from public.money_applied_commands where id = p_command_id and user_id = v_user;
    if found then return v_result; end if;

    execute format('select revision from public.%I where id = $1 and user_id = $2 for update', v_table)
        into v_revision using v_id, v_user;
    if v_revision is null or v_revision <> p_expected_revision then raise exception 'money_conflict'; end if;
    if p_entity = 'savings_goal'
        and (select coalesce(sum(amount_minor), 0) from public.money_savings_events where goal_id = v_id) <> 0 then
        raise exception 'money_conflict: release the money in this goal before deleting it';
    end if;
    -- Accounts with money still set aside are refused by money_account_earmark_archive.
    execute format(
        'update public.%I as r set deleted_at = now(), revision = revision + 1, updated_at = now()%s where id = $1 returning to_jsonb(r)',
        v_table,
        case when p_entity in ('account', 'category') then ', archived_at = coalesce(archived_at, now())' else '' end
    ) into v_result using v_id;
    insert into public.money_applied_commands(id, user_id, entity, record_id, response)
    values (p_command_id, v_user, p_entity, v_id, v_result);
    return v_result;
end;
$$;
revoke all on function public.money_delete_record(uuid, text, jsonb, integer) from public;
revoke all on function public.money_delete_record(uuid, text, jsonb, integer) from anon;
grant execute on function public.money_delete_record(uuid, text, jsonb, integer) to authenticated;
