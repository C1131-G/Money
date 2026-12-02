-- Keep Phase 1 clients able to add tasks until they install the new APK.
alter table public.tasks alter column planned_date set default current_date;
