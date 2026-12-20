package ma.emsi.energytwin.meter.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "measurement")
public class Measurement {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "building_id", nullable = false)
    private Long buildingId;
    @Column(nullable = false)
    private LocalDateTime ts;
    @Column(name = "target_value", nullable = false)
    private double targetValue;
    @Column(nullable = false)
    private boolean imputed;
    /** JSON object {column: value} with every column of the CSV row (the target column included). */
    @Column(columnDefinition = "TEXT")
    private String extra;

    protected Measurement() {}

    public Measurement(Long buildingId, LocalDateTime ts, double targetValue, boolean imputed, String extra) {
        this.buildingId = buildingId;
        this.ts = ts;
        this.targetValue = targetValue;
        this.imputed = imputed;
        this.extra = extra;
    }

    public Long getId() { return id; }
    public Long getBuildingId() { return buildingId; }
    public LocalDateTime getTs() { return ts; }
    public double getTargetValue() { return targetValue; }
    public boolean isImputed() { return imputed; }
    public String getExtra() { return extra; }
}
