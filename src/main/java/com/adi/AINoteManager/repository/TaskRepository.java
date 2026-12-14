package com.adi.AINoteManager.repository;

import com.adi.AINoteManager.model.Task;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface TaskRepository extends JpaRepository<Task, Long> {
    // Spring Data JPA writes the SQL query automatically just from the method name!
    List<Task> findByPriority(String priority);
}