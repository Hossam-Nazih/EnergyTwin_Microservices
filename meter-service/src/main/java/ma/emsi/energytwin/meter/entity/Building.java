package ma.emsi.energytwin.meter.entity;

import jakarta.persistence.*;

import java.util.UUID;

@Entity
@Table(name = "building")
public class Building {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, length = 10)
    private String code;
    @Column(nullable = false, length = 80)
    private String name;
    @Column(nullable = false, length = 40)
    private String timezone = "UTC";
    @Column(name = "step_minutes", nullable = false)
    private int stepMinutes;
    @Column(nullable = false, length = 10)
    private String unit;
    @Column(name = "owner_id")
    private UUID ownerId;

    protected Building() {}

    public Building(String code, String name, String timezone, int stepMinutes, String unit, UUID ownerId) {
        this.code = code;
        this.name = name;
        this.timezone = timezone;
        this.stepMinutes = stepMinutes;
        this.unit = unit;
        this.ownerId = ownerId;
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public String getTimezone() { return timezone; }
    public int getStepMinutes() { return stepMinutes; }
    public String getUnit() { return unit; }
    public UUID getOwnerId() { return ownerId; }
}
