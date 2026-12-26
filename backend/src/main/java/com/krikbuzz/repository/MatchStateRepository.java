package com.krikbuzz.repository;

import com.krikbuzz.model.MatchStateEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MatchStateRepository extends JpaRepository<MatchStateEntity, Long> {
    Optional<MatchStateEntity> findByMatchId(String matchId);
}
