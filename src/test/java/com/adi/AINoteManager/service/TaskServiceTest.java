package com.adi.AINoteManager.service;

import com.adi.AINoteManager.model.Task;
import com.adi.AINoteManager.model.TaskChatMessage;
import com.adi.AINoteManager.repository.TaskChatMessageRepository;
import com.adi.AINoteManager.repository.TaskRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import reactor.core.publisher.Flux;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class TaskServiceTest {

    private TaskRepository taskRepository;
    private TaskChatMessageRepository chatMessageRepository;
    private ChatClient chatClient;
    private ChatClient.ChatClientRequestSpec requestSpec;
    private ChatClient.CallResponseSpec responseSpec;
    private ChatClient.StreamResponseSpec streamResponseSpec;
    private TaskService taskService;

    @BeforeEach
    void setUp() {
        taskRepository = mock(TaskRepository.class);
        chatMessageRepository = mock(TaskChatMessageRepository.class);
        chatClient = mock(ChatClient.class);
        requestSpec = mock(ChatClient.ChatClientRequestSpec.class);
        responseSpec = mock(ChatClient.CallResponseSpec.class);
        streamResponseSpec = mock(ChatClient.StreamResponseSpec.class);

        ChatClient.Builder builder = mock(ChatClient.Builder.class);
        when(builder.build()).thenReturn(chatClient);
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(any(String.class))).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(responseSpec);
        when(requestSpec.stream()).thenReturn(streamResponseSpec);
        when(taskRepository.save(any(Task.class))).thenAnswer(invocation -> invocation.getArgument(0));

        taskService = new TaskService(taskRepository, chatMessageRepository, builder);
    }

    @Test
    void createsPlanWhenRequested() {
        when(responseSpec.content())
                .thenReturn("Prepare interview | HIGH")
                .thenReturn("1. Review Spring Boot\n2. Practice database design\nDefinition of done: Ready for the interview");

        Task task = new Task();
        task.setTitle("Prepare interview");
        task.setRawNotes("Review Spring Boot and database design");
        task.setDraftPlanRequested(true);

        Task savedTask = taskService.createTaskWithAiEnhancement(task);

        assertThat(savedTask.getAiSummary()).isEqualTo("Prepare interview");
        assertThat(savedTask.getPriority()).isEqualTo("HIGH");
        assertThat(savedTask.getAiPlan()).contains("1. Review Spring Boot");
        verify(requestSpec, times(2)).user(any(String.class));
        verify(taskRepository).save(task);
    }

    @Test
    void skipsPlanWhenNotRequested() {
        when(responseSpec.content()).thenReturn("Prepare interview | MEDIUM");

        Task task = new Task();
        task.setTitle("Prepare interview");
        task.setRawNotes("Review Spring Boot and database design");

        Task savedTask = taskService.createTaskWithAiEnhancement(task);

        assertThat(savedTask.getAiPlan()).isNull();
        verify(requestSpec).user(any(String.class));
        verify(taskRepository).save(task);
    }

    @Test
    void removesLabeledPriorityFromSummaryWithoutDelimiter() {
        when(responseSpec.content()).thenReturn("SUMMARY: Create a tailored workout plan. PRIORITY: HIGH");

        Task task = new Task();
        task.setTitle("Weekly home workout plan");

        Task savedTask = taskService.createTaskWithAiEnhancement(task);

        assertThat(savedTask.getAiSummary()).isEqualTo("Create a tailored workout plan.");
        assertThat(savedTask.getPriority()).isEqualTo("HIGH");
    }

    @Test
    void escalatesOverdueIncompleteTaskAndSortsHighPriorityFirst() {
        Task overdue = task("Overdue", "LOW", LocalDate.now().minusDays(1));
        Task high = task("High", "HIGH", LocalDate.now().plusDays(10));
        Task medium = task("Medium", "MEDIUM", LocalDate.now().plusDays(5));
        when(taskRepository.findAll()).thenReturn(List.of(medium, overdue, high));

        List<Task> tasks = taskService.getAllTasks();

        assertThat(tasks).extracting(Task::getTitle)
                .containsExactly("High", "Overdue", "Medium");
        assertThat(overdue.getPriority()).isEqualTo("MEDIUM");
        verify(taskRepository).saveAll(List.of(overdue));
    }

    @Test
    void doesNotEscalateCompletedTask() {
        Task completed = task("Completed", "LOW", LocalDate.now().minusDays(1));
        completed.setCompleted(true);
        when(taskRepository.findAll()).thenReturn(List.of(completed));

        taskService.getAllTasks();

        assertThat(completed.getPriority()).isEqualTo("LOW");
        verify(taskRepository, never()).saveAll(any());
    }

    @Test
    void draftsPlanForExistingTask() {
        Task task = task("Existing task", "MEDIUM", LocalDate.now().plusDays(2));
        task.setRawNotes("Gather requirements and implement");
        when(taskRepository.findById(7L)).thenReturn(java.util.Optional.of(task));
        when(responseSpec.content()).thenReturn("1. **Gather requirements**: Confirm scope.");

        Task updated = taskService.draftPlanForTask(7L);

        assertThat(updated.getAiPlan()).contains("Gather requirements");
        verify(taskRepository).save(task);
    }

    @Test
    void sendsTaskChatMessageWithContext() {
        Task task = task("Existing task", "MEDIUM", LocalDate.now().plusDays(2));
        task.setRawNotes("Gather requirements");
        when(taskRepository.findById(7L)).thenReturn(java.util.Optional.of(task));
        when(chatMessageRepository.findByTaskIdOrderByCreatedAtAsc(7L)).thenReturn(List.of());
        when(chatMessageRepository.save(any(TaskChatMessage.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(responseSpec.content()).thenReturn("Start by confirming the scope.");

        TaskChatMessage response = taskService.sendChatMessage(7L, "What should I do first?");

        assertThat(response.getRole()).isEqualTo("ASSISTANT");
        assertThat(response.getContent()).isEqualTo("Start by confirming the scope.");
        verify(chatMessageRepository, times(2)).save(any(TaskChatMessage.class));
        verify(requestSpec).user(argThat((String prompt) ->
                prompt.contains("Existing task") && prompt.contains("What should I do first?")));
    }

    @Test
    void streamsTaskChatMessageAndPersistsAssistantResponse() {
        Task task = task("Existing task", "MEDIUM", LocalDate.now().plusDays(2));
        task.setRawNotes("Gather requirements");
        when(taskRepository.findById(8L)).thenReturn(java.util.Optional.of(task));
        when(chatMessageRepository.findByTaskIdOrderByCreatedAtAsc(8L)).thenReturn(List.of());
        when(chatMessageRepository.save(any(TaskChatMessage.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(streamResponseSpec.content()).thenReturn(Flux.just("Start ", "by confirming ", "the scope."));

        List<String> chunks = taskService.streamChatMessage(8L, "What should I do first?")
                .collectList()
                .block();

        assertThat(chunks).containsExactly("Start ", "by confirming ", "the scope.");
        verify(chatMessageRepository, times(2)).save(argThat((TaskChatMessage message) ->
                "ASSISTANT".equals(message.getRole())
                        ? "Start by confirming the scope.".equals(message.getContent())
                        : "What should I do first?".equals(message.getContent())));
    }

    private Task task(String title, String priority, LocalDate deadline) {
        Task task = new Task();
        task.setTitle(title);
        task.setPriority(priority);
        task.setExpectedDeadline(deadline);
        return task;
    }
}
