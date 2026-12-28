package com.adi.AINoteManager.repository;

import com.adi.AINoteManager.model.TaskChatMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TaskChatMessageRepository extends JpaRepository<TaskChatMessage, Long> {
    List<TaskChatMessage> findByTaskIdOrderByCreatedAtAsc(Long taskId);
}
