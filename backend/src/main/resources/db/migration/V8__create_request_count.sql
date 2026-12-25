create unlogged table request_count (
    minute         bigint   not null,
    requester_hash char(64) not null,
    request_count  integer  not null,
    primary key (minute, requester_hash)
);
