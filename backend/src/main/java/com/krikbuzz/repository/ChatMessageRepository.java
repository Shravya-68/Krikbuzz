package com.krikbuzz.repository;

import com.krikbuzz.model.ChatMessageEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChatMessageRepository extends JpaRepository<ChatMessageEntity, Long> {
    List<ChatMessageEntity> findTop50ByModerationStatusOrderByIdDesc(String moderationStatus);
    List<ChatMessageEntity> findTop50ByMatchIdAndModerationStatusOrderByIdDesc(String matchId, String moderationStatus);
}
