create table quotations (
 id uuid primary key, repair_request_id uuid not null, provider_id uuid not null, customer_id uuid not null,
 status varchar(30) not null, currency varchar(3) not null, subtotal numeric(12,2) not null,
 tax numeric(12,2) not null, total numeric(12,2) not null, ai_analysis text, created_at timestamp not null, updated_at timestamp not null
);
create table quotation_items (
 id uuid primary key, quotation_id uuid not null references quotations(id) on delete cascade,
 kind varchar(20) not null, description varchar(500) not null, quantity numeric(12,3) not null,
 unit_price numeric(12,2) not null, line_total numeric(12,2) not null
);
create index quotations_repair_request_idx on quotations(repair_request_id);
