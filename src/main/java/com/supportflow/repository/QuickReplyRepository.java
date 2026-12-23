package com.supportflow.repository;

import com.supportflow.entity.QuickReply;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface QuickReplyRepository extends JpaRepository<QuickReply, Long> {
    List<QuickReply> findAllByActiveTrueOrderByCategoryAscTitleAsc();
    Optional<QuickReply> findByShortcut(String shortcut);
    boolean existsByShortcut(String shortcut);
}
