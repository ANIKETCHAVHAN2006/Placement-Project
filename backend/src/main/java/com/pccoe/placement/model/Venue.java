package com.pccoe.placement.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.*;

/** A room, lab or hall the placement cell can book for drives. */
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@Entity
@Table(name = "venues")
public class Venue {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 100)
    private String name;
    @Column(length = 100)
    private String building;
    /** LAB, HALL, CLASSROOM, CABIN or OTHER. */
    @Column(nullable = false, length = 20)
    private String kind = "CLASSROOM";
    private int capacity = 30;
    /** Working computers (labs), for online tests. */
    private int computers = 0;
    @Column(length = 500)
    private String notes;
    private boolean active = true;
    /** Empty = shared by all colleges. */
    @Column(length = 50)
    private String college;

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getBuilding() { return building; }
    public void setBuilding(String building) { this.building = building; }
    public String getKind() { return kind; }
    public void setKind(String kind) { this.kind = kind; }
    public int getCapacity() { return capacity; }
    public void setCapacity(int capacity) { this.capacity = capacity; }
    public int getComputers() { return computers; }
    public void setComputers(int computers) { this.computers = computers; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public String getCollege() { return college; }
    public void setCollege(String college) { this.college = college; }
    public static final List<String> KINDS = List.of("LAB", "HALL", "CLASSROOM", "CABIN", "OTHER");
}
