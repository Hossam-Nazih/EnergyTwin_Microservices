-- event_pending: AlertRaised not yet confirmed by the broker (retried by AlertOutbox)
ALTER TABLE alert ADD COLUMN event_pending BOOLEAN NOT NULL DEFAULT FALSE;
-- owner of the threshold at the time the alert was raised; only they (or an ADMIN) may acknowledge it
ALTER TABLE alert ADD COLUMN owner_id VARCHAR(64);
UPDATE alert SET owner_id = (SELECT t.created_by FROM threshold t WHERE t.id = alert.threshold_id);
