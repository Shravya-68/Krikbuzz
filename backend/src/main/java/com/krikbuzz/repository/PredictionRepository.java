package com.krikbuzz.repository;

import com.krikbuzz.model.PredictionEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PredictionRepository extends JpaRepository<PredictionEntity, Long> {
    Optional<PredictionEntity> findByUserIdAndMatchIdAndCycleNumberAndInningsAndOverNumberAndMarket(
        Long userId, String matchId, int cycleNumber, int innings, int overNumber, String market
    );
    List<PredictionEntity> findByUserIdAndCycleNumber(Long userId, int cycleNumber);
    List<PredictionEntity> findByMatchIdAndCycleNumberAndInningsAndOverNumberAndResolvedFalse(
        String matchId, int cycleNumber, int innings, int overNumber
    );
    List<PredictionEntity> findByCycleNumberAndResolvedFalse(int cycleNumber);
}
