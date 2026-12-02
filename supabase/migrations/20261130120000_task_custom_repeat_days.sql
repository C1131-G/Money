-- Weekly tasks can repeat on several chosen weekdays.
-- They are stored as 'days:<mask>', where bit 0 is Monday and bit 6 is Sunday (1..127),
-- the same layout habits.days_mask uses.
alter table public.tasks drop constraint if exists tasks_frequency_check;

alter table public.tasks add constraint tasks_frequency_check
  check (
    frequency in ('once', 'daily', 'weekdays', 'weekly')
    -- CASE keeps the cast from running on values that don't match the pattern.
    or case
      when frequency ~ '^days:[0-9]{1,3}$' then substr(frequency, 6)::integer between 1 and 127
      else false
    end
  );
