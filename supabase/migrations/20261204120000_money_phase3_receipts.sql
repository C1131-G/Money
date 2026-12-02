-- Phase 3 owns only Cmon receipt records and the private Cmon Storage bucket.
create table public.money_receipts (
    id uuid primary key,
    user_id uuid not null references auth.users(id) on delete cascade,
    operation_id uuid not null references public.money_operations(id),
    file_name text not null check (length(file_name) between 1 and 120),
    mime_type text not null check (mime_type = 'application/pdf' or mime_type like 'image/%'),
    size_bytes bigint not null check (size_bytes between 1 and 10485760),
    storage_path text not null unique,
    created_at timestamptz not null default now(),
    deleted_at timestamptz
);
create index money_receipts_operation_idx on public.money_receipts(operation_id) where deleted_at is null;
create index money_receipts_owner_idx on public.money_receipts(user_id);
alter table public.money_receipts enable row level security;
create policy money_receipts_read on public.money_receipts for select to authenticated using ((select auth.uid()) = user_id);
grant select on public.money_receipts to authenticated;

insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('cmon-receipts', 'cmon-receipts', false, 10485760, array['image/*', 'application/pdf']);

create policy cmon_receipts_upload on storage.objects for insert to authenticated
with check (
    bucket_id = 'cmon-receipts'
    and (storage.foldername(name))[1] = (select auth.uid())::text
    and exists (
        select 1 from public.money_operations o
        where o.id::text = (storage.foldername(name))[2]
          and o.user_id = (select auth.uid()) and o.deleted_at is null
    )
);
create policy cmon_receipts_read on storage.objects for select to authenticated
using (bucket_id = 'cmon-receipts' and (storage.foldername(name))[1] = (select auth.uid())::text);
create policy cmon_receipts_delete on storage.objects for delete to authenticated
using (bucket_id = 'cmon-receipts' and (storage.foldername(name))[1] = (select auth.uid())::text);

create function public.money_save_receipt(
    p_id uuid,
    p_operation_id uuid,
    p_file_name text,
    p_mime_type text,
    p_size_bytes bigint,
    p_storage_path text,
    p_deleted boolean
) returns public.money_receipts
language plpgsql security definer set search_path = '' as $$
declare
    v_user uuid := auth.uid();
    v_existing public.money_receipts;
    v_result public.money_receipts;
    v_extension text;
begin
    if v_user is null then raise exception 'Not signed in'; end if;
    if p_id is null or p_operation_id is null then raise exception 'Invalid receipt'; end if;
    perform pg_advisory_xact_lock(hashtextextended(p_operation_id::text, 0));
    select * into v_existing from public.money_receipts where id = p_id and user_id = v_user for update;
    if p_deleted then
        if v_existing.id is null then raise exception 'Receipt not found'; end if;
        update public.money_receipts set deleted_at = coalesce(deleted_at, now()) where id = p_id returning * into v_result;
        return v_result;
    end if;
    if p_file_name is null or length(p_file_name) not between 1 and 120 or p_size_bytes not between 1 and 10485760 then
        raise exception 'Invalid receipt';
    end if;
    v_extension := case p_mime_type
        when 'application/pdf' then 'pdf'
        when 'image/jpeg' then 'jpg'
        when 'image/png' then 'png'
        when 'image/webp' then 'webp'
        when 'image/heic' then 'heic'
        when 'image/heif' then 'heif'
        when 'image/gif' then 'gif'
        else null end;
    if v_extension is null or p_storage_path <> format('%s/%s/%s.%s', v_user, p_operation_id, p_id, v_extension) then
        raise exception 'Invalid receipt path or type';
    end if;
    if v_existing.id is not null then
        if v_existing.operation_id <> p_operation_id or v_existing.storage_path <> p_storage_path or v_existing.deleted_at is not null then
            raise exception 'Receipt conflict';
        end if;
        return v_existing;
    end if;
    if not exists (select 1 from public.money_operations where id = p_operation_id and user_id = v_user and deleted_at is null) then
        raise exception 'Invalid receipt transaction';
    end if;
    if (select count(*) from public.money_receipts where operation_id = p_operation_id and deleted_at is null) >= 3 then
        raise exception 'Receipt limit reached';
    end if;
    if not exists (select 1 from storage.objects where bucket_id = 'cmon-receipts' and name = p_storage_path and owner_id = v_user::text) then
        raise exception 'Receipt file not uploaded';
    end if;
    insert into public.money_receipts (id, user_id, operation_id, file_name, mime_type, size_bytes, storage_path)
    values (p_id, v_user, p_operation_id, p_file_name, p_mime_type, p_size_bytes, p_storage_path)
    returning * into v_result;
    return v_result;
end;
$$;
revoke all on function public.money_save_receipt(uuid,uuid,text,text,bigint,text,boolean) from public;
grant execute on function public.money_save_receipt(uuid,uuid,text,text,bigint,text,boolean) to authenticated;
