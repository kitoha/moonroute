create table bus_section_time (
    version_id      bigint      not null references timetable_version (id) on delete cascade,
    source_route_id varchar(20) not null,
    seq             smallint    not null,
    hour            smallint    not null,
    from_stop_id    bigint      not null,
    to_stop_id      bigint      not null,
    travel_sec      integer     not null,
    primary key (version_id, source_route_id, seq, hour),
    constraint bus_section_time_hour_check check (hour between 20 and 27),
    constraint bus_section_time_travel_sec_check check (travel_sec > 0)
);
