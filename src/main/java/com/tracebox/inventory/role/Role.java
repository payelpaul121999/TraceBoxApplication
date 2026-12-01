package com.tracebox.inventory.role;

import com.tracebox.inventory.common.enums.RoleName;
import jakarta.persistence.*;

@Entity
@Table(name = "roles")
public class Role {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "role_name", nullable = false, unique = true, length = 30)
    private RoleName roleName;

    @Column(length = 255)
    private String description;

    protected Role() { }

    public Role(RoleName roleName, String description) {
        this.roleName = roleName;
        this.description = description;
    }

    public Long getId() { return id; }
    public RoleName getRoleName() { return roleName; }
    public void setRoleName(RoleName roleName) { this.roleName = roleName; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
}
