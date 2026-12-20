package ma.emsi.energytwin.auth.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "role")
public class Role {
    @Id
    private Integer id;
    @Column(nullable = false, unique = true, length = 20)
    private String name;

    protected Role() {}

    public Integer getId() { return id; }
    public String getName() { return name; }
}
