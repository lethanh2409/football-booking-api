package com.footballbooking.chat;

import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    /** Newest first; reverse it to get chronological order. */
    @Query("SELECT m FROM ChatMessage m WHERE m.conversation.id = :conversationId ORDER BY m.id DESC")
    List<ChatMessage> findLatest(@Param("conversationId") Long conversationId, Pageable pageable);

    List<ChatMessage> findByConversationIdOrderByIdAsc(Long conversationId);
}
