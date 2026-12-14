package com.adi.AINoteManager.model;

import jakarta.persistence.*;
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

    private String priority; // HIGH, MEDIUM, LOW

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
    public String getPriority() { return priority; }
    public void setPriority(String priority) { this.priority = priority; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}