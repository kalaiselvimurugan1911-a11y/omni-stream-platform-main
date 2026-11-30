package com.example.multicaststreaming.multicast;

import jakarta.persistence.*;

@Entity
@Table(name = "multicast_groups")
public class MulticastGroup {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "group_name", nullable = false, unique = true)
    private String groupName;

    /**
     * Phase 2: add fields like multicastIp, port, active flag, etc.
     */

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getGroupName() {
        return groupName;
    }

    public void setGroupName(String groupName) {
        this.groupName = groupName;
    }
}
