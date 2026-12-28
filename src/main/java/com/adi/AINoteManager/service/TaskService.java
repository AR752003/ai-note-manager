package com.adi.AINoteManager.service;

import com.adi.AINoteManager.model.Task;
import com.adi.AINoteManager.model.TaskChatMessage;
import com.adi.AINoteManager.repository.TaskChatMessageRepository;
import com.adi.AINoteManager.repository.TaskRepository;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service // Registers this class as a "Spring Bean" managed by the Spring Container
public class TaskService {

    private static final Set<String> VALID_PRIORITIES = Set.of("HIGH", "MEDIUM", "LOW");
    private static final Pattern LABELED_PRIORITY = Pattern.compile(
            "(?i)\\bPRIORITY\\s*:\\s*(HIGH|MEDIUM|LOW)\\b");
    private static final Comparator<Task> PRIORITY_ORDER = Comparator
            .comparingInt((Task task) -> priorityRank(task.getPriority()))
            .thenComparing(
                    Task::getExpectedDeadline,
                    Comparator.nullsLast(Comparator.naturalOrder()));

    private final TaskRepository taskRepository;
    private final TaskChatMessageRepository chatMessageRepository;
    private final ChatClient chatClient;

    // Constructor Dependency Injection: Spring automatically passes in the required beans
    public TaskService(
            TaskRepository taskRepository,
            TaskChatMessageRepository chatMessageRepository,
            ChatClient.Builder chatClientBuilder) {
        this.taskRepository = taskRepository;
        this.chatMessageRepository = chatMessageRepository;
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

        if (task.isDraftPlanRequested()) {
            task.setAiPlan(createPlan(title, notes));
        }

        escalateOverdueTask(task, LocalDate.now());

        // Save to database via Hibernate/JPA
        return taskRepository.save(task);
    }

    public Flux<TaskStreamEvent> streamCreateTask(Task task) {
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

        AtomicReference<StringBuilder> aiResponse = new AtomicReference<>(new StringBuilder());
        Flux<TaskStreamEvent> summaryStream = chatClient.prompt()
                .user(prompt)
                .stream()
                .content()
                .switchIfEmpty(Mono.just(""))
                .doOnNext(chunk -> aiResponse.get().append(chunk))
                .doOnComplete(() -> applyAiOutput(task, aiResponse.get().toString()))
                .map(chunk -> new TaskStreamEvent("summary", chunk));

        Flux<TaskStreamEvent> planStream = task.isDraftPlanRequested()
                ? streamPlan(title, notes)
                        .doOnNext(chunk -> task.setAiPlan(
                                (task.getAiPlan() == null ? "" : task.getAiPlan()) + chunk))
                        .doOnComplete(() -> {
                            if (task.getAiPlan() == null || task.getAiPlan().isBlank()) {
                                task.setAiPlan("No plan could be generated.");
                            }
                        })
                        .map(chunk -> new TaskStreamEvent("plan", chunk))
                : Flux.empty();

        Flux<TaskStreamEvent> done = Mono.fromCallable(() -> {
                    escalateOverdueTask(task, LocalDate.now());
                    return taskRepository.save(task);
                })
                .subscribeOn(Schedulers.boundedElastic())
                .map(savedTask -> new TaskStreamEvent("done", savedTask))
                .flux();

        return Flux.concat(summaryStream, planStream, done);
    }

    private Flux<String> streamPlan(String title, String notes) {
        String prompt = """
                Draft a practical action plan for this task.
                Use concise numbered steps, include dependencies or prerequisites when relevant,
                and end with a short definition of done. Do not add introductory or concluding prose.

                Title: %s
                Notes: %s
                """.formatted(title, notes);

        return chatClient.prompt()
                .user(prompt)
                .stream()
                .content()
                .switchIfEmpty(Mono.just(""));
    }

    public record TaskStreamEvent(String event, Object data) {}

    private String createPlan(String title, String notes) {
        String prompt = """
                Draft a practical action plan for this task.
                Use concise numbered steps, include dependencies or prerequisites when relevant,
                and end with a short definition of done. Do not add introductory or concluding prose.

                Title: %s
                Notes: %s
                """.formatted(title, notes);

        String plan = chatClient.prompt()
                .user(prompt)
                .call()
                .content();

        return plan != null && !plan.isBlank() ? plan.trim() : "No plan could be generated.";
    }

    private void applyAiOutput(Task task, String aiResponse) {
        if (aiResponse == null || aiResponse.isBlank()) {
            task.setAiSummary(task.getRawNotes());
            task.setPriority("MEDIUM");
            return;
        }

        String response = aiResponse.trim();
        Matcher priorityMatcher = LABELED_PRIORITY.matcher(response);
        String normalizedPriority = "MEDIUM";

        if (priorityMatcher.find()) {
            normalizedPriority = priorityMatcher.group(1).toUpperCase();
        }

        String summaryPart = response;
        if (response.contains("|")) {
            String[] parts = response.split("\\|", 2);
            summaryPart = parts[0];

            if (!priorityMatcher.find()) {
                String rawPriority = parts[1]
                        .replaceAll("[^A-Za-z]", "")
                        .toUpperCase();
                if (VALID_PRIORITIES.contains(rawPriority)) {
                    normalizedPriority = rawPriority;
                }
            }
        } else {
            summaryPart = priorityMatcher.replaceAll("");
        }

        String cleanSummary = summaryPart
                .replaceFirst("(?i)^SUMMARY:\\s*", "")
                .replaceAll("\\s+", " ")
                .replaceFirst("[\\s,;]+$", "")
                .trim();

        task.setAiSummary(cleanSummary);
        task.setPriority(normalizedPriority);
    }

    public List<Task> getAllTasks() {
        return refreshAndSort(taskRepository.findAll());
    }

    public List<Task> getTasksByPriority(String priority) {
        return refreshAndSort(taskRepository.findByPriority(priority.toUpperCase()));
    }

    public Task setCompleted(Long id, boolean completed) {
        Task task = taskRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Task not found: " + id));
        task.setCompleted(completed);
        return taskRepository.save(task);
    }

    public Task draftPlanForTask(Long id) {
        Task task = taskRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Task not found: " + id));
        task.setAiPlan(createPlan(task.getTitle(), task.getRawNotes()));
        return taskRepository.save(task);
    }

    public List<TaskChatMessage> getChatMessages(Long taskId) {
        requireTask(taskId);
        return chatMessageRepository.findByTaskIdOrderByCreatedAtAsc(taskId);
    }

    public TaskChatMessage sendChatMessage(Long taskId, String message) {
        Task task = requireTask(taskId);
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("Message cannot be blank.");
        }

        List<TaskChatMessage> history = chatMessageRepository
                .findByTaskIdOrderByCreatedAtAsc(taskId);

        TaskChatMessage userMessage = new TaskChatMessage();
        userMessage.setTask(task);
        userMessage.setRole("USER");
        userMessage.setContent(message.trim());
        chatMessageRepository.save(userMessage);

        String response = chatClient.prompt()
                .user(buildChatPrompt(task, history, userMessage.getContent()))
                .call()
                .content();

        TaskChatMessage assistantMessage = new TaskChatMessage();
        assistantMessage.setTask(task);
        assistantMessage.setRole("ASSISTANT");
        assistantMessage.setContent(
                response != null && !response.isBlank() ? response.trim() : "I could not generate a response.");
        return chatMessageRepository.save(assistantMessage);
    }

    public Flux<String> streamChatMessage(Long taskId, String message) {
        Task task = requireTask(taskId);
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("Message cannot be blank.");
        }

        List<TaskChatMessage> history = chatMessageRepository
                .findByTaskIdOrderByCreatedAtAsc(taskId);

        TaskChatMessage userMessage = new TaskChatMessage();
        userMessage.setTask(task);
        userMessage.setRole("USER");
        userMessage.setContent(message.trim());
        chatMessageRepository.save(userMessage);

        AtomicReference<StringBuilder> response = new AtomicReference<>(new StringBuilder());
        Flux<String> stream = chatClient.prompt()
                .user(buildChatPrompt(task, history, userMessage.getContent()))
                .stream()
                .content()
                .switchIfEmpty(Mono.just("I could not generate a response."));

        return stream
                .doOnNext(chunk -> response.get().append(chunk))
                .doOnComplete(() -> {
                    String content = response.get().toString().trim();
                    if (content.isBlank()) {
                        content = "I could not generate a response.";
                    }
                    TaskChatMessage assistantMessage = new TaskChatMessage();
                    assistantMessage.setTask(task);
                    assistantMessage.setRole("ASSISTANT");
                    assistantMessage.setContent(content);
                    chatMessageRepository.save(assistantMessage);
                });
    }

    private Task requireTask(Long taskId) {
        return taskRepository.findById(taskId)
                .orElseThrow(() -> new IllegalArgumentException("Task not found: " + taskId));
    }

    private String buildChatPrompt(Task task, List<TaskChatMessage> history, String message) {
        StringBuilder prompt = new StringBuilder("""
                You are discussing one specific task with its owner.
                Use the task context and conversation history. Be concise, practical, and helpful.
                Do not repeat the task details unless needed.

                Task title: %s
                Task notes: %s
                AI summary: %s
                AI plan: %s

                Conversation:
                """.formatted(
                        task.getTitle(),
                        task.getRawNotes(),
                        task.getAiSummary(),
                        task.getAiPlan()));

        history.forEach(chatMessage ->
                prompt.append(chatMessage.getRole()).append(": ")
                        .append(chatMessage.getContent()).append("\n"));
        prompt.append("USER: ").append(message);
        return prompt.toString();
    }

    private List<Task> refreshAndSort(List<Task> tasks) {
        LocalDate today = LocalDate.now();
        List<Task> changedTasks = tasks.stream()
                .filter(task -> escalateOverdueTask(task, today))
                .toList();

        if (!changedTasks.isEmpty()) {
            taskRepository.saveAll(changedTasks);
        }

        return tasks.stream()
                .sorted(PRIORITY_ORDER)
                .toList();
    }

    private boolean escalateOverdueTask(Task task, LocalDate today) {
        if (task.isCompleted()
                || task.getExpectedDeadline() == null
                || !task.getExpectedDeadline().isBefore(today)) {
            return false;
        }

        String priority = task.getPriority();
        if ("LOW".equals(priority)) {
            task.setPriority("MEDIUM");
            return true;
        }
        if ("MEDIUM".equals(priority)) {
            task.setPriority("HIGH");
            return true;
        }
        return false;
    }

    private static int priorityRank(String priority) {
        if ("HIGH".equals(priority)) {
            return 0;
        }
        if ("MEDIUM".equals(priority)) {
            return 1;
        }
        return 2;
    }

    public void deleteTask(Long id) {
        taskRepository.deleteById(id);
    }
}