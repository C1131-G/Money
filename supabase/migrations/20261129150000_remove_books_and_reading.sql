-- Keep weekly reviews while removing the discontinued book feature.
create or replace function public.delete_my_routine_data()
returns void
language plpgsql
security invoker
set search_path = ''
as $$
begin
  if (select auth.uid()) is null then
    raise exception 'Authentication required';
  end if;
  delete from public.habit_checkins where user_id = (select auth.uid());
  delete from public.weekly_reviews where user_id = (select auth.uid());
  delete from public.daily_reviews where user_id = (select auth.uid());
  delete from public.habits where user_id = (select auth.uid());
  delete from public.tasks where user_id = (select auth.uid());
end;
$$;

drop table public.reading_entries;
drop table public.books;
