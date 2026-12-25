create table meeting_daily_count (
    meet_date         date   primary key,
    meeting_count     bigint not null,
    participant_count bigint not null
);

create table meeting_creation_count (
    created_on    date    primary key,
    meeting_count integer not null
);

insert into meeting_creation_count (created_on, meeting_count)
select (created_at at time zone 'Asia/Seoul')::date, count(*)
from meeting
group by 1;
