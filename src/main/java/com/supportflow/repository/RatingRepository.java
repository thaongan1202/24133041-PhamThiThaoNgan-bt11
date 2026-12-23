package com.supportflow.repository;

import com.supportflow.entity.Rating;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface RatingRepository extends JpaRepository<Rating, Long> {
    Optional<Rating> findByConversationId(Long conversationId);

    @Query("SELECT AVG(r.score) FROM Rating r")
    Double findAverageScore();
}
