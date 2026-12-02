-- A single transaction removes only the caller's Routine records.
-- The account is retained so the user can sign in again with an empty space.
grant delete on public.tasks, public.daily_reviews, public.habits, public.habit_checkins,
  public.books, public.reading_entries, public.weekly_reviews to authenticated;

create policy "users can delete their reviews" on public.daily_reviews
  for delete to authenticated using ((select auth.uid()) = user_id);
create policy "users can delete their habits" on public.habits
  for delete to authenticated using ((select auth.uid()) = user_id);
create policy "users can delete their checkins" on public.habit_checkins
  for delete to authenticated using ((select auth.uid()) = user_id);
create policy "users can delete their books" on public.books
  for delete to authenticated using ((select auth.uid()) = user_id);
create policy "users can delete their reading" on public.reading_entries
  for delete to authenticated using ((select auth.uid()) = user_id);
create policy "users can delete their weekly reviews" on public.weekly_reviews
  for delete to authenticated using ((select auth.uid()) = user_id);

create function public.delete_my_routine_data()
returns void
language plpgsql
security invoker
set search_path = ''
as $$
begin
  if (select auth.uid()) is null then
    raise exception 'Authentication required';
  end if;
  delete from public.reading_entries where user_id = (select auth.uid());
  delete from public.habit_checkins where user_id = (select auth.uid());
  delete from public.weekly_reviews where user_id = (select auth.uid());
  delete from public.daily_reviews where user_id = (select auth.uid());
  delete from public.books where user_id = (select auth.uid());
  delete from public.habits where user_id = (select auth.uid());
  delete from public.tasks where user_id = (select auth.uid());
end;
$$;

revoke all on function public.delete_my_routine_data() from public, anon;
grant execute on function public.delete_my_routine_data() to authenticated;
