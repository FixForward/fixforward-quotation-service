-- Ownership-scoped lookups must remain efficient as quotation volume grows.
create index quotations_customer_owner_idx on quotations(customer_id, repair_request_id);
create index quotations_provider_owner_idx on quotations(provider_id, repair_request_id);
