package com.adi.AINoteManager.service;

import com.adi.AINoteManager.model.Task;
import com.adi.AINoteManager.repository.TaskRepository;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;
import java.util.List;
import java.util.Set;

@Service // Registers this class as a "Spring Bean" managed by the Spring Container
public class TaskService {

    private static final Set<String> VALID_PRIORITIES = Set.of("HIGH", "MEDIUM", "LOW");

    private final TaskRepository taskRepository;
    private final ChatClient chatClient;

    // Constructor Dependency Injection: Spring automatically passes in the required beans
    public TaskService(TaskRepository taskRepository, ChatClient.Builder chatClientBuilder) {
        this.taskRepository = taskRepository;
        this.chatClient = chatClientBuilder.build();
    }

    public Task createTaskWithAiEnhancement(Task task) {
        String title = task.getTitle() != null ? task.getTitle() : "";
        String notes = task.getRawNotes() != null ? task.getRawNotes() : "";

        String prompt = """
                Analyze the following task notes.
                1. Provide a concise 1-sentence summary.
                2. Suggest a priority strictly from: HIGH, MEDIUM, or LOW.
                Respond on a single line in this exact format with no extra text:
                SUMMARY | PRIORITY

                Title: %s
                Notes: %s
                """.formatted(title, notes);

        String aiResponse = chatClient.prompt()
                .user(prompt)
                .call()
                .content();

        applyAiOutput(task, aiResponse);

        // Save to database via Hibernate/JPA
        return taskRepository.save(task);
    }

    private void applyAiOutput(Task task, String aiResponse) {
        if (aiResponse == null || aiResponse.isBlank()) {
            task.setAiSummary(task.getRawNotes());
            task.setPriority("MEDIUM");
            return;
        }

        if (!aiResponse.contains("|")) {
            task.setAiSummary(aiResponse.trim());
            task.setPriority("MEDIUM");
            return;
        }

        String[] parts = aiResponse.split("\\|", 2);
        String cleanSummary = parts[0]
                .replaceFirst("(?i)^SUMMARY:\\s*", "")
                .trim();

        String rawPriority = parts[1]
                .replaceFirst("(?i)^PRIORITY:\\s*", "")
                .replaceAll("[^A-Za-z]", "")
                .toUpperCase();

        String normalizedPriority = VALID_PRIORITIES.contains(rawPriority) ? rawPriority : "MEDIUM";

        task.setAiSummary(cleanSummary);
        task.setPriority(normalizedPriority);
    }

    public List<Task> getAllTasks() {
        return taskRepository.findAll();
    }

    public List<Task> getTasksByPriority(String priority) {
        return taskRepository.findByPriority(priority.toUpperCase());
    }

    public void deleteTask(Long id) {
        taskRepository.deleteById(id);
    }
}