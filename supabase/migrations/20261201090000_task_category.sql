-- Tasks can be split into work and personal. Older tasks keep null and count as personal.
alter table public.tasks
  add column if not exists category text
    check (category is null or category in ('work', 'personal'));
