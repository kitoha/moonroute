alter table participant drop constraint participant_status_check;

alter table participant
    add constraint participant_status_check
    check (status in ('DONE', 'PARTIAL', 'WALKABLE', 'UNSUPPORTED', 'NO_ROUTE', 'FAILED'));
