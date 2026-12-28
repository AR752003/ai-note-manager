package com.adi.AINoteManager.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity // Tells Hibernate: "Create a database table named 'tasks' for this class"
@Table(name = "tasks")
public class Task {

    @Id // Primary Key
    @GeneratedValue(strategy = GenerationType.IDENTITY) // Auto-increment ID (1, 2, 3...)
    private Long id;

    @Column(nullable = false)
    private String title;

    @Column(length = 2000)
    private String rawNotes;

    @Column(length = 1000)
    private String aiSummary; // Generated automatically by Spring AI

    @Column(length = 4000)
    private String aiPlan;

    private String priority; // HIGH, MEDIUM, LOW

    private LocalDate expectedDeadline;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean completed;

    @Transient
    private boolean draftPlanRequested;

    private LocalDateTime createdAt = LocalDateTime.now();

    // Standard Getters and Setters (or use @Data if you added Lombok)
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getRawNotes() { return rawNotes; }
    public void setRawNotes(String rawNotes) { this.rawNotes = rawNotes; }
    public String getAiSummary() { return aiSummary; }
    public void setAiSummary(String aiSummary) { this.aiSummary = aiSummary; }
    public String getAiPlan() { return aiPlan; }
    public void setAiPlan(String aiPlan) { this.aiPlan = aiPlan; }
    public String getPriority() { return priority; }
    public void setPriority(String priority) { this.priority = priority; }
    public LocalDate getExpectedDeadline() { return expectedDeadline; }
    public void setExpectedDeadline(LocalDate expectedDeadline) { this.expectedDeadline = expectedDeadline; }
    public boolean isCompleted() { return completed; }
    public void setCompleted(boolean completed) { this.completed = completed; }
    public boolean isDraftPlanRequested() { return draftPlanRequested; }
    public void setDraftPlanRequested(boolean draftPlanRequested) { this.draftPlanRequested = draftPlanRequested; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}