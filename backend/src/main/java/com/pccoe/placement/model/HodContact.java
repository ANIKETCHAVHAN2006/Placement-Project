package com.pccoe.placement.model;

import jakarta.persistence.*;

/** Someone who gets the weekly report for a branch (usually the head of department). College email addresses only. */
@Entity
@Table(name = "hod_contacts")
public class HodContact {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 100)
    private String department;
    /** Empty = the branch's students in every college. */
    @Column(length = 50)
    private String college;
    @Column(length = 150)
    private String name;
    @Column(nullable = false, length = 200)
    private String email;
    private boolean active = true;

    public Long getId() { return id; }
    public String getDepartment() { return department; }
    public void setDepartment(String v) { this.department = v; }
    public String getCollege() { return college; }
    public void setCollege(String v) { this.college = v; }
    public String getName() { return name; }
    public void setName(String v) { this.name = v; }
    public String getEmail() { return email; }
    public void setEmail(String v) { this.email = v; }
    public boolean isActive() { return active; }
    public void setActive(boolean v) { this.active = v; }
}
