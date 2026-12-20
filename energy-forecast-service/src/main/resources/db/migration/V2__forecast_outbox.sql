-- ForecastCreated not yet confirmed by the broker (retried by ForecastOutbox)
ALTER TABLE forecast ADD COLUMN event_pending BOOLEAN NOT NULL DEFAULT FALSE;
