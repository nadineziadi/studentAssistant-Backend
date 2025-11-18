package com.example.plagiat.repository;

import com.example.plagiat.entity.Essay;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EssayRepository extends JpaRepository<Essay, Long> {
    List<Essay> findBySubject(String subject);

    List<Essay> findByUserId(Long userId);

    List<Essay> findByUsername(String username);

    List<Essay> findByIsPlagiarismChecked(Boolean checked);
}
