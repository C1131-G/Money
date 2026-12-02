-- Tasks can carry a checklist of steps, stored as a small JSON list of {text, done}.
alter table public.tasks
  add column if not exists steps text
    check (steps is null or char_length(steps) <= 20000);
