package com.pccoe.placement.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.*;

/** The visiting company team: arrival, travel, stay, food, equipment and the placement cell's checklist for the day. */
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@Entity
@Table(name = "drive_visits")
public class DriveVisit {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true)
    private Long opportunityId;
    private Integer teamSize;
    /** One person per line: name, role, phone. */
    @Column(length = org.hibernate.Length.LONG)
    private String teamMembers;
    private LocalDateTime arrivalAt;
    private LocalDateTime departureAt;
    /** CAR, TRAIN, FLIGHT, BUS or OTHER. */
    @Column(length = 20)
    private String travelMode;
    @Column(length = 200)
    private String travelDetails;
    private boolean pickupNeeded;
    @Column(length = 200)
    private String pickupPoint;
    @Column(length = 150)
    private String pickupBy;
    private boolean stayNeeded;
    @Column(length = 200)
    private String stayAt;
    private Integer stayNights;
    private Integer meals;
    @Column(length = 300)
    private String dietaryNotes;
    @Column(length = 500)
    private String equipment;
    @Column(length = 150)
    private String facultyHost;
    @Column(length = 20)
    private String hostPhone;
    @Column(length = org.hibernate.Length.LONG)
    private String notes;
    /** [{item, done, by}] */
    @Convert(converter = JsonConverters.MapList.class)
    @Column(length = org.hibernate.Length.LONG32)
    private List<Map<String, String>> checklist = new ArrayList<>();
    private LocalDateTime updatedAt;
    @Column(length = 100)
    private String updatedBy;
    /** When the company last changed its part (team, travel, food). */
    private LocalDateTime recruiterUpdatedAt;

    public Long getId() { return id; }
    public Long getOpportunityId() { return opportunityId; }
    public void setOpportunityId(Long opportunityId) { this.opportunityId = opportunityId; }
    public Integer getTeamSize() { return teamSize; }
    public void setTeamSize(Integer teamSize) { this.teamSize = teamSize; }
    public String getTeamMembers() { return teamMembers; }
    public void setTeamMembers(String teamMembers) { this.teamMembers = teamMembers; }
    public LocalDateTime getArrivalAt() { return arrivalAt; }
    public void setArrivalAt(LocalDateTime arrivalAt) { this.arrivalAt = arrivalAt; }
    public LocalDateTime getDepartureAt() { return departureAt; }
    public void setDepartureAt(LocalDateTime departureAt) { this.departureAt = departureAt; }
    public String getTravelMode() { return travelMode; }
    public void setTravelMode(String travelMode) { this.travelMode = travelMode; }
    public String getTravelDetails() { return travelDetails; }
    public void setTravelDetails(String travelDetails) { this.travelDetails = travelDetails; }
    public boolean isPickupNeeded() { return pickupNeeded; }
    public void setPickupNeeded(boolean pickupNeeded) { this.pickupNeeded = pickupNeeded; }
    public String getPickupPoint() { return pickupPoint; }
    public void setPickupPoint(String pickupPoint) { this.pickupPoint = pickupPoint; }
    public String getPickupBy() { return pickupBy; }
    public void setPickupBy(String pickupBy) { this.pickupBy = pickupBy; }
    public boolean isStayNeeded() { return stayNeeded; }
    public void setStayNeeded(boolean stayNeeded) { this.stayNeeded = stayNeeded; }
    public String getStayAt() { return stayAt; }
    public void setStayAt(String stayAt) { this.stayAt = stayAt; }
    public Integer getStayNights() { return stayNights; }
    public void setStayNights(Integer stayNights) { this.stayNights = stayNights; }
    public Integer getMeals() { return meals; }
    public void setMeals(Integer meals) { this.meals = meals; }
    public String getDietaryNotes() { return dietaryNotes; }
    public void setDietaryNotes(String dietaryNotes) { this.dietaryNotes = dietaryNotes; }
    public String getEquipment() { return equipment; }
    public void setEquipment(String equipment) { this.equipment = equipment; }
    public String getFacultyHost() { return facultyHost; }
    public void setFacultyHost(String facultyHost) { this.facultyHost = facultyHost; }
    public String getHostPhone() { return hostPhone; }
    public void setHostPhone(String hostPhone) { this.hostPhone = hostPhone; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public List<Map<String, String>> getChecklist() { return checklist; }
    public void setChecklist(List<Map<String, String>> checklist) { this.checklist = checklist; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
    public String getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(String updatedBy) { this.updatedBy = updatedBy; }
    public LocalDateTime getRecruiterUpdatedAt() { return recruiterUpdatedAt; }
    public void setRecruiterUpdatedAt(LocalDateTime recruiterUpdatedAt) { this.recruiterUpdatedAt = recruiterUpdatedAt; }
}
