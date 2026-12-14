package com.adi.AINoteManager.controller;

import com.adi.AINoteManager.model.Task;
import com.adi.AINoteManager.service.TaskService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController // Combines @Controller + @ResponseBody (automatically converts Java objects to JSON)
@RequestMapping("/api/tasks")
public class TaskController {

    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    // POST http://localhost:8080/api/tasks
    @PostMapping
    public ResponseEntity<Task> createTask(@RequestBody Task task) {
        Task savedTask = taskService.createTaskWithAiEnhancement(task);
        return new ResponseEntity<>(savedTask, HttpStatus.CREATED);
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
}