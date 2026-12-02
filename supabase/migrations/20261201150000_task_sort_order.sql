-- The order a person dragged their tasks into for a day. Null keeps the default time order.
alter table public.tasks
  add column if not exists sort_order integer
    check (sort_order is null or sort_order between 0 and 10000);
