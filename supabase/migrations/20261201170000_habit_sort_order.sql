-- The order a person dragged their habits into. Null keeps the newest-first order.
alter table public.habits
  add column if not exists sort_order integer
    check (sort_order is null or sort_order between 0 and 10000);
