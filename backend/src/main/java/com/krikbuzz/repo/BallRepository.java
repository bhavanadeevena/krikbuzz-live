
package com.krikbuzz.repo;

import com.krikbuzz.model.Ball;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BallRepository extends JpaRepository<Ball, Long> {

    List<Ball> findByMatchIdAndSeqGreaterThanOrderBySeqAsc(
            String matchId, long seq
    );

    Optional<Ball> findTopByMatchIdOrderBySeqDesc(String matchId);

    Optional<Ball> findTopByMatchIdAndInningsOrderBySeqDesc(
            String matchId, int innings
    );

    List<Ball> findByMatchIdOrderBySeqAsc(String matchId);

    Optional<Ball> findTopByOrderByIdDesc();
}
