-- Call history (a new kind of shared item) and a "ringing" status for callers.
-- Only widens two checks; no data is changed or removed. Safe to run twice.

alter table public.items drop constraint if exists items_kind_check;
alter table public.items add constraint items_kind_check check (kind in (
  'message','reaction','receipt','quick','txn','category','budget',
  'event','task','check','goal','progress','memory','sticker','call'));

alter table public.call_signals drop constraint if exists call_signals_type_check;
alter table public.call_signals add constraint call_signals_type_check
  check (type in ('offer','ringing','answer','end','decline','busy'));
