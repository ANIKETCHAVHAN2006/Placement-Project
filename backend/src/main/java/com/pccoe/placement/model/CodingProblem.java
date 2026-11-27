package com.pccoe.placement.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A coding practice problem. Sample tests (input, output, optional explanation) are shown to students;
 * hidden tests are only used to judge submissions and never leave the server.
 */
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@Entity
@Table(name = "coding_problems")
public class CodingProblem {
    public static final List<String> DIFFICULTIES = List.of("EASY", "MEDIUM", "HARD");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 150)
    private String title;
    @Column(nullable = false, length = 10)
    private String difficulty = "EASY";
    @Column(length = org.hibernate.Length.LONG)
    private String statement;
    @Column(length = 2000)
    private String inputFormat;
    @Column(length = 2000)
    private String outputFormat;
    @Column(length = 2000)
    private String constraintsText;
    /** e.g. "arrays, strings"; also company names that asked it. */
    @Column(length = 500)
    private String tags;
    private int timeLimitMs = 2000;
    @Convert(converter = JsonConverters.MapList.class)
    @Column(length = org.hibernate.Length.LONG32)
    private List<Map<String, String>> samples = new ArrayList<>();
    @Convert(converter = JsonConverters.MapList.class)
    @Column(length = org.hibernate.Length.LONG32)
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.WRITE_ONLY)
    private List<Map<String, String>> hidden = new ArrayList<>();
    /** Students only see published problems. */
    private boolean published;
    /** Only used inside coding tests (not in the open practice list). */
    private boolean testOnly;
    private String createdBy;
    private LocalDateTime createdAt = LocalDateTime.now();
    private LocalDateTime updatedAt = LocalDateTime.now();

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDifficulty() { return difficulty; }
    public void setDifficulty(String difficulty) { this.difficulty = difficulty; }
    public String getStatement() { return statement; }
    public void setStatement(String statement) { this.statement = statement; }
    public String getInputFormat() { return inputFormat; }
    public void setInputFormat(String inputFormat) { this.inputFormat = inputFormat; }
    public String getOutputFormat() { return outputFormat; }
    public void setOutputFormat(String outputFormat) { this.outputFormat = outputFormat; }
    public String getConstraintsText() { return constraintsText; }
    public void setConstraintsText(String constraintsText) { this.constraintsText = constraintsText; }
    public String getTags() { return tags; }
    public void setTags(String tags) { this.tags = tags; }
    public int getTimeLimitMs() { return timeLimitMs; }
    public void setTimeLimitMs(int timeLimitMs) { this.timeLimitMs = timeLimitMs; }
    public List<Map<String, String>> getSamples() { return samples == null ? new ArrayList<>() : samples; }
    public void setSamples(List<Map<String, String>> samples) { this.samples = samples; }
    /** Never serialised to JSON (write-only): use hiddenTests() on the server. */
    public List<Map<String, String>> getHidden() { return hidden == null ? new ArrayList<>() : hidden; }
    public void setHidden(List<Map<String, String>> hidden) { this.hidden = hidden; }
    public List<Map<String, String>> hiddenTests() { return getHidden(); }
    public boolean isPublished() { return published; }
    public void setPublished(boolean published) { this.published = published; }
    public boolean isTestOnly() { return testOnly; }
    public void setTestOnly(boolean testOnly) { this.testOnly = testOnly; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
