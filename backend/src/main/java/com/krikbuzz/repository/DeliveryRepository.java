package com.krikbuzz.repository;

import com.krikbuzz.model.DeliveryEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeliveryRepository extends JpaRepository<DeliveryEntity, Long> {
    List<DeliveryEntity> findTop30ByCycleNumberOrderByIdDesc(int cycleNumber);
    List<DeliveryEntity> findTop20ByOrderByIdDesc();
    List<DeliveryEntity> findByMatchIdAndSeqGreaterThanOrderBySeqAsc(String matchId, int since);
    List<DeliveryEntity> findTop30ByMatchIdOrderBySeqDesc(String matchId);
}
