package com.adi.AINoteManager.controller;

import com.adi.AINoteManager.model.Task;
import com.adi.AINoteManager.model.TaskChatMessage;
import com.adi.AINoteManager.service.TaskService;
import tools.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import java.util.List;

@RestController // Combines @Controller + @ResponseBody (automatically converts Java objects to JSON)
@RequestMapping("/api/tasks")
public class TaskController {

    private final TaskService taskService;
    private final ObjectMapper objectMapper;

    public TaskController(TaskService taskService, ObjectMapper objectMapper) {
        this.taskService = taskService;
        this.objectMapper = objectMapper;
    }

    // POST http://localhost:8080/api/tasks
    @PostMapping
    public ResponseEntity<Task> createTask(@RequestBody Task task) {
        Task savedTask = taskService.createTaskWithAiEnhancement(task);
        return new ResponseEntity<>(savedTask, HttpStatus.CREATED);
    }

    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> createTaskStream(@RequestBody Task task) {
        return taskService.streamCreateTask(task)
                .map(event -> {
                    try {
                        String data = objectMapper.writeValueAsString(event.data());
                        return ServerSentEvent.<String>builder(data)
                                .event(event.event())
                                .build();
                    } catch (Exception exception) {
                        throw new IllegalStateException("Could not serialize task stream event.", exception);
                    }
                });
    }

    // GET http://localhost:8080/api/tasks
    @GetMapping
    public ResponseEntity<List<Task>> getAllTasks() {
        return ResponseEntity.ok(taskService.getAllTasks());
    }

    // GET http://localhost:8080/api/tasks/priority/HIGH
    @GetMapping("/priority/{level}")
    public ResponseEntity<List<Task>> getByPriority(@PathVariable String level) {
        return ResponseEntity.ok(taskService.getTasksByPriority(level));
    }

    // DELETE http://localhost:8080/api/tasks/1
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteTask(@PathVariable Long id) {
        taskService.deleteTask(id);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/complete")
    public ResponseEntity<Task> setCompleted(@PathVariable Long id, @RequestBody CompletionUpdate update) {
        return ResponseEntity.ok(taskService.setCompleted(id, update.completed()));
    }

    @PostMapping("/{id}/plan")
    public ResponseEntity<Task> draftPlan(@PathVariable Long id) {
        return ResponseEntity.ok(taskService.draftPlanForTask(id));
    }

    @GetMapping("/{id}/messages")
    public ResponseEntity<List<TaskChatMessage>> getMessages(@PathVariable Long id) {
        return ResponseEntity.ok(taskService.getChatMessages(id));
    }

    @PostMapping("/{id}/messages")
    public ResponseEntity<TaskChatMessage> sendMessage(
            @PathVariable Long id,
            @RequestBody ChatMessageRequest request) {
        if (request == null || request.message() == null || request.message().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Message cannot be blank.");
        }
        return ResponseEntity.ok(taskService.sendChatMessage(id, request.message()));
    }

    @PostMapping(value = "/{id}/messages/stream", produces = MediaType.TEXT_PLAIN_VALUE)
    public Flux<String> streamMessage(
            @PathVariable Long id,
            @RequestBody ChatMessageRequest request) {
        if (request == null || request.message() == null || request.message().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Message cannot be blank.");
        }
        return taskService.streamChatMessage(id, request.message());
    }

    public record CompletionUpdate(boolean completed) {
    }

    public record ChatMessageRequest(String message) {
    }
}