CREATE TABLE forecast (
  id             UUID PRIMARY KEY,
  building_id    BIGINT       NOT NULL,
  model_slug     VARCHAR(20)  NOT NULL,
  model_version  VARCHAR(40)  NOT NULL,
  issued_at      TIMESTAMP    NOT NULL,
  prediction_for TIMESTAMP    NOT NULL,
  horizon_minutes INT         NOT NULL,
  predicted_value DOUBLE PRECISION NOT NULL,
  unit           VARCHAR(10)  NOT NULL,
  interval_low   DOUBLE PRECISION NOT NULL,
  interval_high  DOUBLE PRECISION NOT NULL,
  latency_ms     DOUBLE PRECISION,
  alert_raised   BOOLEAN      NOT NULL DEFAULT FALSE,
  actual_value   DOUBLE PRECISION,
  abs_error      DOUBLE PRECISION,
  created_at     TIMESTAMP    NOT NULL
);
CREATE INDEX idx_forecast_building_pred ON forecast (building_id, prediction_for DESC);
