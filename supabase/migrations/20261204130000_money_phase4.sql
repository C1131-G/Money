-- Cmon Phase 4 adds only money-prefixed objects. Other apps' data is unchanged.
create table public.money_recurring_templates (
    id uuid primary key,
    user_id uuid not null references auth.users(id) on delete cascade,
    name text not null check (length(trim(name)) between 1 and 80),
    kind text not null check (kind in ('income','expense','transfer','card_purchase','card_payment','debt_payment','debt_collection')),
    cadence text not null check (cadence in ('daily','weekly','monthly','yearly')),
    start_on date not null,
    end_on date check (end_on is null or end_on >= start_on),
    amount_minor bigint not null check (amount_minor > 0),
    from_account_id uuid references public.money_accounts(id),
    to_account_id uuid references public.money_accounts(id),
    category_id uuid references public.money_categories(id),
    debt_id uuid references public.money_debts(id),
    card_id uuid references public.money_cards(id),
    note text not null default '' check (length(note) <= 500),
    archived boolean not null default false,
    revision integer not null default 1,
    updated_at timestamptz not null default now()
);
create index money_recurring_templates_owner_idx on public.money_recurring_templates(user_id);
alter table public.money_recurring_templates enable row level security;
create policy money_recurring_templates_read on public.money_recurring_templates for select to authenticated using ((select auth.uid()) = user_id);
revoke all on public.money_recurring_templates from anon, authenticated;
grant select on public.money_recurring_templates to authenticated;

create table public.money_recurring_decisions (
    id uuid primary key,
    user_id uuid not null references auth.users(id) on delete cascade,
    template_id uuid not null references public.money_recurring_templates(id),
    scheduled_on date not null,
    status text not null check (status in ('confirmed','skipped')),
    operation_id uuid references public.money_operations(id),
    revision integer not null default 1,
    updated_at timestamptz not null default now(),
    unique (template_id, scheduled_on),
    check ((status = 'confirmed') = (operation_id is not null))
);
create index money_recurring_decisions_owner_idx on public.money_recurring_decisions(user_id);
create unique index money_recurring_decisions_operation_idx on public.money_recurring_decisions(operation_id) where operation_id is not null;
alter table public.money_recurring_decisions enable row level security;
create policy money_recurring_decisions_read on public.money_recurring_decisions for select to authenticated using ((select auth.uid()) = user_id);
revoke all on public.money_recurring_decisions from anon, authenticated;
grant select on public.money_recurring_decisions to authenticated;

create table public.money_savings_goals (
    id uuid primary key,
    user_id uuid not null references auth.users(id) on delete cascade,
    name text not null check (length(trim(name)) between 1 and 80),
    target_minor bigint not null check (target_minor > 0),
    created_on date not null,
    target_on date check (target_on is null or target_on >= created_on),
    archived boolean not null default false,
    revision integer not null default 1,
    updated_at timestamptz not null default now()
);
create index money_savings_goals_owner_idx on public.money_savings_goals(user_id);
alter table public.money_savings_goals enable row level security;
create policy money_savings_goals_read on public.money_savings_goals for select to authenticated using ((select auth.uid()) = user_id);
revoke all on public.money_savings_goals from anon, authenticated;
grant select on public.money_savings_goals to authenticated;

create table public.money_savings_events (
    id uuid primary key,
    user_id uuid not null references auth.users(id) on delete cascade,
    goal_id uuid not null references public.money_savings_goals(id),
    account_id uuid not null references public.money_accounts(id),
    amount_minor bigint not null check (amount_minor <> 0),
    entry_date date not null,
    note text not null default '' check (length(note) <= 500),
    revision integer not null default 1,
    updated_at timestamptz not null default now()
);
create index money_savings_events_owner_idx on public.money_savings_events(user_id);
create index money_savings_events_account_idx on public.money_savings_events(account_id);
create index money_savings_events_goal_idx on public.money_savings_events(goal_id);
alter table public.money_savings_events enable row level security;
create policy money_savings_events_read on public.money_savings_events for select to authenticated using ((select auth.uid()) = user_id);
revoke all on public.money_savings_events from anon, authenticated;
grant select on public.money_savings_events to authenticated;

create function public.money_prevent_earmark_archive() returns trigger language plpgsql set search_path = '' as $$
begin
    if new.archived_at is not null and old.archived_at is null
        and (select coalesce(sum(amount_minor),0) from public.money_savings_events where account_id = new.id) <> 0 then
        raise exception 'money_conflict: release savings earmarks before archiving account';
    end if;
    return new;
end;
$$;
create trigger money_account_earmark_archive before update of archived_at on public.money_accounts
for each row execute function public.money_prevent_earmark_archive();

create function public.money_apply_phase4(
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
    v_from uuid := nullif(p_record->>'from_account_id','')::uuid;
    v_to uuid := nullif(p_record->>'to_account_id','')::uuid;
    v_category uuid := nullif(p_record->>'category_id','')::uuid;
    v_debt uuid := nullif(p_record->>'debt_id','')::uuid;
    v_card uuid := nullif(p_record->>'card_id','')::uuid;
    v_goal uuid := nullif(p_record->>'goal_id','')::uuid;
    v_account uuid := nullif(p_record->>'account_id','')::uuid;
    v_template uuid := nullif(p_record->>'template_id','')::uuid;
    v_operation uuid := nullif(p_record->>'operation_id','')::uuid;
    v_kind text := p_record->>'kind';
    v_amount bigint;
    v_balance bigint;
    v_earmarked bigint;
    v_cadence text;
    v_start date;
    v_scheduled date;
begin
    if v_user is null then raise exception 'Not signed in'; end if;
    if p_command_id is null or v_id is null or p_expected_revision < 0 then raise exception 'Invalid command'; end if;
    select response into v_result from public.money_applied_commands where id = p_command_id and user_id = v_user;
    if found then return v_result; end if;
    perform pg_advisory_xact_lock(hashtextextended(v_id::text, 0));
    select response into v_result from public.money_applied_commands where id = p_command_id and user_id = v_user;
    if found then return v_result; end if;

    if p_entity = 'recurring_template' then
        if v_kind not in ('income','expense','transfer','card_purchase','card_payment','debt_payment','debt_collection')
            or p_record->>'cadence' not in ('daily','weekly','monthly','yearly')
            or length(trim(p_record->>'name')) not between 1 and 80
            or length(coalesce(p_record->>'note','')) > 500
            or (p_record->>'amount_minor')::bigint <= 0 then raise exception 'Invalid recurring template'; end if;
        if (v_from is not null) <> (v_kind in ('expense','transfer','card_payment','debt_payment'))
            or (v_to is not null) <> (v_kind in ('income','transfer','debt_collection'))
            or (v_category is not null) <> (v_kind in ('income','expense','card_purchase'))
            or (v_card is not null) <> (v_kind in ('card_purchase','card_payment'))
            or (v_debt is not null) <> (v_kind in ('debt_payment','debt_collection'))
            or (v_from is not null and v_from = v_to) then raise exception 'Invalid recurring links'; end if;
        if v_from is not null and not exists (select 1 from public.money_accounts where id = v_from and user_id = v_user) then raise exception 'Invalid account'; end if;
        if v_to is not null and not exists (select 1 from public.money_accounts where id = v_to and user_id = v_user) then raise exception 'Invalid account'; end if;
        if v_category is not null and not exists (select 1 from public.money_categories where id = v_category and user_id = v_user and kind = case when v_kind = 'income' then 'income' else 'expense' end) then raise exception 'Invalid category'; end if;
        if v_card is not null and not exists (select 1 from public.money_cards where id = v_card and user_id = v_user and deleted_at is null) then raise exception 'Invalid card'; end if;
        if v_debt is not null and not exists (select 1 from public.money_debts where id = v_debt and user_id = v_user and deleted_at is null and ((v_kind = 'debt_collection' and kind = 'lent') or (v_kind = 'debt_payment' and kind in ('borrowed','loan')))) then raise exception 'Invalid debt'; end if;
        select to_jsonb(t) into v_existing from public.money_recurring_templates t where id = v_id and user_id = v_user for update;
        if v_existing is null then
            if p_expected_revision <> 0 then raise exception 'money_conflict'; end if;
            insert into public.money_recurring_templates(id,user_id,name,kind,cadence,start_on,end_on,amount_minor,from_account_id,to_account_id,category_id,debt_id,card_id,note,archived)
            values (v_id,v_user,trim(p_record->>'name'),v_kind,p_record->>'cadence',(p_record->>'start_on')::date,nullif(p_record->>'end_on','')::date,(p_record->>'amount_minor')::bigint,v_from,v_to,v_category,v_debt,v_card,coalesce(p_record->>'note',''),coalesce((p_record->>'archived')::boolean,false));
        else
            if (v_existing->>'revision')::integer <> p_expected_revision then raise exception 'money_conflict'; end if;
            if (v_existing->>'kind' <> v_kind or v_existing->>'cadence' <> p_record->>'cadence' or v_existing->>'start_on' <> p_record->>'start_on') and exists (select 1 from public.money_recurring_decisions where template_id = v_id) then raise exception 'money_conflict: schedule has decisions'; end if;
            if exists (select 1 from public.money_recurring_decisions where template_id = v_id and scheduled_on > nullif(p_record->>'end_on','')::date) then raise exception 'money_conflict: end date precedes a decision'; end if;
            update public.money_recurring_templates set name = trim(p_record->>'name'),kind = v_kind,cadence = p_record->>'cadence',start_on = (p_record->>'start_on')::date,end_on = nullif(p_record->>'end_on','')::date,amount_minor = (p_record->>'amount_minor')::bigint,from_account_id = v_from,to_account_id = v_to,category_id = v_category,debt_id = v_debt,card_id = v_card,note = coalesce(p_record->>'note',''),archived = coalesce((p_record->>'archived')::boolean,false),revision = revision + 1,updated_at = now() where id = v_id;
        end if;
        select to_jsonb(t) into v_result from public.money_recurring_templates t where id = v_id;
    elsif p_entity = 'recurring_decision' then
        if p_expected_revision <> 0 then raise exception 'money_conflict'; end if;
        if exists (select 1 from public.money_recurring_decisions where id = v_id) then raise exception 'money_conflict'; end if;
        if p_record->>'status' not in ('confirmed','skipped') or (v_operation is not null) <> (p_record->>'status' = 'confirmed') then raise exception 'Invalid decision'; end if;
        v_scheduled := (p_record->>'scheduled_on')::date;
        select cadence,start_on into v_cadence,v_start from public.money_recurring_templates
        where id = v_template and user_id = v_user and start_on <= v_scheduled and (end_on is null or end_on >= v_scheduled);
        if not found then raise exception 'Invalid schedule'; end if;
        if (v_cadence = 'weekly' and (v_scheduled - v_start) % 7 <> 0)
            or (v_cadence in ('monthly','yearly') and extract(day from v_scheduled)::integer <>
                least(extract(day from v_start)::integer,extract(day from (date_trunc('month',v_scheduled)::date + interval '1 month - 1 day'))::integer))
            or (v_cadence = 'yearly' and extract(month from v_scheduled) <> extract(month from v_start)) then raise exception 'Invalid schedule date'; end if;
        if v_operation is not null and not exists (select 1 from public.money_operations o join public.money_recurring_templates t on t.id = v_template where o.id = v_operation and o.user_id = v_user and o.deleted_at is null and o.kind = t.kind) then raise exception 'Invalid confirmed operation'; end if;
        if exists (select 1 from public.money_recurring_decisions where template_id = v_template and scheduled_on = (p_record->>'scheduled_on')::date) then raise exception 'money_conflict'; end if;
        insert into public.money_recurring_decisions(id,user_id,template_id,scheduled_on,status,operation_id)
        values (v_id,v_user,v_template,(p_record->>'scheduled_on')::date,p_record->>'status',v_operation);
        select to_jsonb(d) into v_result from public.money_recurring_decisions d where id = v_id;
    elsif p_entity = 'savings_goal' then
        if length(trim(p_record->>'name')) not between 1 and 80 or (p_record->>'target_minor')::bigint <= 0 then raise exception 'Invalid goal'; end if;
        select to_jsonb(g) into v_existing from public.money_savings_goals g where id = v_id and user_id = v_user for update;
        if v_existing is null then
            if p_expected_revision <> 0 then raise exception 'money_conflict'; end if;
            insert into public.money_savings_goals(id,user_id,name,target_minor,created_on,target_on,archived)
            values (v_id,v_user,trim(p_record->>'name'),(p_record->>'target_minor')::bigint,(p_record->>'created_on')::date,nullif(p_record->>'target_on','')::date,coalesce((p_record->>'archived')::boolean,false));
        else
            if (v_existing->>'revision')::integer <> p_expected_revision then raise exception 'money_conflict'; end if;
            if v_existing->>'created_on' <> p_record->>'created_on' then raise exception 'Goal creation date cannot change'; end if;
            update public.money_savings_goals set name = trim(p_record->>'name'),target_minor = (p_record->>'target_minor')::bigint,target_on = nullif(p_record->>'target_on','')::date,archived = coalesce((p_record->>'archived')::boolean,false),revision = revision + 1,updated_at = now() where id = v_id;
        end if;
        select to_jsonb(g) into v_result from public.money_savings_goals g where id = v_id;
    elsif p_entity = 'savings_event' then
        if p_expected_revision <> 0 then raise exception 'money_conflict'; end if;
        if exists (select 1 from public.money_savings_events where id = v_id) then raise exception 'money_conflict'; end if;
        v_amount := (p_record->>'amount_minor')::bigint;
        if v_amount = 0 or length(coalesce(p_record->>'note','')) > 500 or (p_record->>'entry_date')::date > current_date then raise exception 'Invalid savings event'; end if;
        if not exists (select 1 from public.money_savings_goals where id = v_goal and user_id = v_user and (archived = false or v_amount < 0)) then raise exception 'Invalid goal'; end if;
        select a.opening_balance_minor into v_balance from public.money_accounts a where a.id = v_account and a.user_id = v_user and a.archived_at is null and a.opened_on <= (p_record->>'entry_date')::date for update;
        if not found then raise exception 'Invalid account'; end if;
        select v_balance + coalesce(sum(case when o.to_account_id = v_account then o.amount_minor else 0 end),0) - coalesce(sum(case when o.from_account_id = v_account then o.amount_minor else 0 end),0) into v_balance
        from public.money_operations o where o.user_id = v_user and o.deleted_at is null;
        select coalesce(sum(amount_minor),0) into v_earmarked from public.money_savings_events where account_id = v_account and user_id = v_user;
        if v_amount > 0 and v_amount > v_balance - v_earmarked then raise exception 'money_conflict: earmark exceeds available balance'; end if;
        if v_amount < 0 and -v_amount > (select coalesce(sum(amount_minor),0) from public.money_savings_events where account_id = v_account and goal_id = v_goal and user_id = v_user) then raise exception 'money_conflict: withdrawal exceeds earmark'; end if;
        insert into public.money_savings_events(id,user_id,goal_id,account_id,amount_minor,entry_date,note)
        values (v_id,v_user,v_goal,v_account,v_amount,(p_record->>'entry_date')::date,coalesce(p_record->>'note',''));
        select to_jsonb(e) into v_result from public.money_savings_events e where id = v_id;
    else
        raise exception 'Unknown Phase 4 entity';
    end if;
    insert into public.money_applied_commands(id,user_id,entity,record_id,response)
    values (p_command_id,v_user,p_entity,v_id,v_result);
    return v_result;
end;
$$;
revoke all on function public.money_apply_phase4(uuid,text,jsonb,integer) from public;
revoke all on function public.money_apply_phase4(uuid,text,jsonb,integer) from anon;
grant execute on function public.money_apply_phase4(uuid,text,jsonb,integer) to authenticated;
