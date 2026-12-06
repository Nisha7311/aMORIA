-- Smart recurring reminders ("routines") that one partner can send to the other, and the
-- answers (done / skipped) the recipient gives. Needs 0001-0008. Adds only; nothing is removed.
--
-- Personal routines are never uploaded: they live only on the phone that made them.

alter table public.items drop constraint if exists items_kind_check;
alter table public.items add constraint items_kind_check check (kind in (
  'message','reaction','receipt','quick','txn','category','budget',
  'event','task','check','goal','progress','memory','sticker','call',
  'recurring','cycle','nudge','nudgelog','routine','routinelog'));
