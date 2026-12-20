package ma.emsi.energytwin.common.events;

/** RabbitMQ topology agreed in Sprint 2 (section 2.9 of the design document). */
public final class EventNames {
    private EventNames() {}

    public static final String EXCHANGE = "energytwin.events";

    public static final String RK_OBSERVATIONS_IMPORTED = "meter.observations.imported";
    public static final String RK_FORECAST_CREATED = "forecast.created";
    public static final String RK_ALERT_RAISED = "threshold.alert.raised";

    public static final String Q_FORECAST_OBSERVATIONS = "forecast.q.observations";
    public static final String Q_THRESHOLD_FORECASTS = "threshold.q.forecasts";
    public static final String Q_FORECAST_ALERTS = "forecast.q.alerts";
    public static final String DLQ_SUFFIX = ".dlq";
}
