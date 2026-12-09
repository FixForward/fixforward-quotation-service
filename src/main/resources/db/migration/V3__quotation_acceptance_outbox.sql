create table quotation_outbox_events (
    event_id uuid primary key,
    event_type varchar(120) not null,
    schema_version integer not null,
    aggregate_type varchar(80) not null,
    aggregate_id uuid not null,
    routing_key varchar(180) not null,
    payload text not null,
    occurred_at timestamp with time zone not null,
    published_at timestamp with time zone,
    publish_attempts integer not null default 0,
    last_error varchar(1000)
);
create index quotation_outbox_pending_idx
    on quotation_outbox_events(published_at, occurred_at);
