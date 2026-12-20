-- set while ObservationsImported is not yet confirmed by the broker (retried by ImportOutbox)
ALTER TABLE import_job ADD COLUMN event_from TIMESTAMP;
ALTER TABLE import_job ADD COLUMN event_to TIMESTAMP;
