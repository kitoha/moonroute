create table meeting (
    id               uuid             primary key,
    code             varchar(8)       not null,
    title            varchar(50),
    place_name       varchar(100)     not null,
    place_lat        double precision not null,
    place_lng        double precision not null,
    meet_date        date             not null,
    day_type         varchar(20)      not null,
    owner_token_hash varchar(64),
    created_at       timestamptz      not null,
    expires_at       timestamptz      not null,
    constraint meeting_code_key unique (code),
    constraint meeting_day_type_check check (day_type in ('WEEKDAY', 'SATURDAY', 'HOLIDAY'))
);

create table participant (
    id              uuid        primary key,
    meeting_id      uuid        not null,
    nickname        varchar(20),
    home_label      varchar(100),
    edit_token_hash varchar(64),
    status          varchar(20) not null,
    deadline_at     timestamptz,
    arrive_at       timestamptz,
    route_summary   jsonb,
    other_options   jsonb,
    has_estimate    boolean     not null,
    created_at      timestamptz not null,
    updated_at      timestamptz not null,
    constraint participant_meeting_id_fkey foreign key (meeting_id) references meeting (id),
    constraint participant_status_check check (status in ('DONE', 'PARTIAL', 'UNSUPPORTED', 'NO_ROUTE', 'FAILED'))
);

create index participant_meeting_id_idx on participant (meeting_id);
