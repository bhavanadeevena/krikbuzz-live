package com.krikbuzz.repo;

import com.krikbuzz.model.Prediction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.*;

public interface PredictionRepository extends JpaRepository<Prediction, Long> {

    Optional<Prediction> findByUserIdAndMatchIdAndInningsAndOverNumber(
            Long uid, String mid, int innings, int overNumber
    );

    List<Prediction> findByMatchId(String matchId);

    // Get predictions for a particular over
    List<Prediction> findByMatchIdAndInningsAndOverNumber(
            String matchId, int innings, int overNumber
    );
}