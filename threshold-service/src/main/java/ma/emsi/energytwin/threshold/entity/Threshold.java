package ma.emsi.energytwin.threshold.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "threshold")
public class Threshold {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "building_id", nullable = false, length = 64)
    private String buildingId;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(name = "\"value\"", nullable = false)
    private double value;

    @Column(nullable = false, length = 20)
    private String unit;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AlertLevel level;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_by", nullable = false, length = 64)
    private String createdBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    protected Threshold() {}

    public Threshold(String buildingId, String name, double value, String unit, AlertLevel level,
                     boolean active, String createdBy) {
        this.buildingId = buildingId;
        this.name = name;
        this.value = value;
        this.unit = (unit == null || unit.isBlank()) ? "kW" : unit;
        this.level = level;
        this.active = active;
        this.createdBy = createdBy;
        this.createdAt = LocalDateTime.now();
    }

    public void update(String buildingId, String name, double value, String unit, AlertLevel level, boolean active) {
        this.buildingId = buildingId;
        this.name = name;
        this.value = value;
        this.unit = (unit == null || unit.isBlank()) ? this.unit : unit;
        this.level = level;
        this.active = active;
    }

    public Long getId() { return id; }
    public String getBuildingId() { return buildingId; }
    public String getName() { return name; }
    public double getValue() { return value; }
    public String getUnit() { return unit; }
    public AlertLevel getLevel() { return level; }
    public boolean isActive() { return active; }
    public String getCreatedBy() { return createdBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}

