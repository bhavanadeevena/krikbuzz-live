
package com.krikbuzz.service;

import com.krikbuzz.model.Ball;
import com.krikbuzz.model.Prediction;
import com.krikbuzz.repo.BallRepository;
import com.krikbuzz.repo.PredictionRepository;
import com.krikbuzz.ws.LiveSocketHandler;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class LiveService {

    private static final int MAX_OVERS = 20;
    private static final int MAX_WICKETS = 10;

    private final BallRepository repo;
    private final PredictionRepository predictionRepo;
    private final LiveSocketHandler ws;

    private volatile String activeMatchId = "demo";

    public LiveService(
            BallRepository r,
            PredictionRepository p,
            LiveSocketHandler w) {

        repo = r;
        predictionRepo = p;
        ws = w;

        // Resume an unfinished match after a backend restart.
        var latest = repo.findTopByOrderByIdDesc();

        if (latest.isPresent()) {
            String previousMatchId = latest.get().matchId;

            if (isMatchComplete(previousMatchId)) {
                activeMatchId = nextMatchId(previousMatchId);
            } else {
                activeMatchId = previousMatchId;
            }
        }
    }

    public String getCurrentMatchId() {
        return activeMatchId;
    }

    public boolean isKnownMatch(String matchId) {
        return matchId != null &&
                (matchId.equals(activeMatchId) ||
                 repo.findTopByMatchIdOrderBySeqDesc(matchId).isPresent());
    }

    private String nextMatchId(String previousId) {

        if (previousId == null || previousId.equals("demo")) {
            return "demo-2";
        }

        if (previousId.matches("demo-\\d+")) {
            int number = Integer.parseInt(
                    previousId.substring(5)
            );

            return "demo-" + (number + 1);
        }

        return "demo-2";
    }

    private boolean isMatchComplete(String matchId) {

        var latest = repo.findTopByMatchIdOrderBySeqDesc(matchId);

        return latest.isPresent()
                && latest.get().innings == 2
                && isInningsComplete(latest.get());
    }

    @Scheduled(fixedRate = 3000)
    public synchronized void tick() {

        // Start a fresh match after the previous one finishes.
        if (isMatchComplete(activeMatchId)) {
            activeMatchId = nextMatchId(activeMatchId);
        }

        createBall(activeMatchId);
    }

    public synchronized Ball createBall() {
        return createBall(activeMatchId);
    }

    public synchronized Ball createBall(String matchId) {

        var latestMatchBall =
                repo.findTopByMatchIdOrderBySeqDesc(matchId);

        int innings = 1;

        if (latestMatchBall.isPresent()) {

            Ball previous = latestMatchBall.get();

            if (previous.innings == 1 &&
                    isInningsComplete(previous)) {

                innings = 2;

            } else if (previous.innings == 2 &&
                    isInningsComplete(previous)) {

                return previous;

            } else {
                innings = previous.innings;
            }
        }

        var lastInningsBall =
                repo.findTopByMatchIdAndInningsOrderBySeqDesc(
                        matchId, innings
                );

        int totalLegal = lastInningsBall
                .map(b -> b.overNumber * 6 + b.ballInOver)
                .orElse(0);

        int currentWickets = lastInningsBall
                .map(b -> b.wickets)
                .orElse(0);

        if (totalLegal >= MAX_OVERS * 6 ||
                currentWickets >= MAX_WICKETS) {

            return lastInningsBall.orElse(null);
        }

        long seq = latestMatchBall
                .map(b -> b.seq + 1)
                .orElse(1L);

        int[] possibleRuns = {0, 0, 1, 1, 2, 2, 3, 4, 4, 6};

        int runs = possibleRuns[
                ThreadLocalRandom.current().nextInt(
                        possibleRuns.length
                )
        ];

        boolean wicket =
                ThreadLocalRandom.current().nextInt(20) == 0;

        int overNumber = totalLegal / 6;
        int ballInOver = (totalLegal % 6) + 1;

        Ball b = new Ball();

        b.matchId = matchId;
        b.seq = seq;
        b.innings = innings;

        b.overNumber = overNumber;
        b.ballInOver = ballInOver;

        b.runs = runs;
        b.wicket = wicket;

        b.wickets = currentWickets + (wicket ? 1 : 0);

        b.totalRuns = lastInningsBall
                .map(x -> x.totalRuns + runs)
                .orElse(runs);

        b.legal = true;

        b.batter = innings == 1
                ? "IND Demo Batter"
                : "World XI Batter";

        b.bowler = innings == 1
                ? "World XI Bowler"
                : "IND Demo Bowler";

        if (wicket) {
            b.commentary = "WICKET! Batter dismissed.";
        } else if (runs == 0) {
            b.commentary = "Dot ball. No runs scored.";
        } else if (runs == 4) {
            b.commentary = "FOUR! Beautiful boundary.";
        } else if (runs == 6) {
            b.commentary = "SIX! Huge hit over the boundary.";
        } else {
            b.commentary = runs + " run(s) scored.";
        }

        Ball saved = repo.save(b);

        if (saved.ballInOver == 6 ||
                isInningsComplete(saved)) {

            calculatePredictionPoints(
                    saved.matchId,
                    saved.innings,
                    saved.overNumber
            );
        }

        ws.broadcast(saved);

        return saved;
    }

    private boolean isInningsComplete(Ball ball) {

        int legalBalls =
                ball.overNumber * 6 + ball.ballInOver;

        if (ball.wickets >= MAX_WICKETS ||
                legalBalls >= MAX_OVERS * 6) {
            return true;
        }

        if (ball.innings == 2) {

            int firstInningsScore = repo
                    .findTopByMatchIdAndInningsOrderBySeqDesc(
                            ball.matchId, 1
                    )
                    .map(first -> first.totalRuns)
                    .orElse(0);

            return ball.totalRuns > firstInningsScore;
        }

        return false;
    }

    private void calculatePredictionPoints(
            String matchId,
            int innings,
            int overNumber) {

        List<Ball> overBalls =
                repo.findByMatchIdOrderBySeqAsc(matchId)
                        .stream()
                        .filter(b ->
                                b.innings == innings &&
                                b.overNumber == overNumber
                        )
                        .toList();

        int actualRuns = overBalls.stream()
                .mapToInt(b -> b.runs)
                .sum();

        String actualBucket = getBucket(actualRuns);

        List<Prediction> overPredictions =
                predictionRepo
                        .findByMatchIdAndInningsAndOverNumber(
                                matchId, innings, overNumber
                        );

        for (Prediction prediction : overPredictions) {

            if (prediction.points != null) {
                continue;
            }

            if (prediction.bucket.equals(actualBucket)) {
                prediction.points = 10;
            } else if (areAdjacent(
                    prediction.bucket, actualBucket)) {
                prediction.points = 3;
            } else {
                prediction.points = 0;
            }

            predictionRepo.save(prediction);
        }
    }

    private String getBucket(int runs) {

        if (runs <= 5) return "0-5";
        if (runs <= 10) return "6-10";

        return "11+";
    }

    private boolean areAdjacent(
            String predicted,
            String actual) {

        String[] buckets = {"0-5", "6-10", "11+"};

        int predictedIndex = -1;
        int actualIndex = -1;

        for (int i = 0; i < buckets.length; i++) {
            if (buckets[i].equals(predicted)) {
                predictedIndex = i;
            }

            if (buckets[i].equals(actual)) {
                actualIndex = i;
            }
        }

        return predictedIndex >= 0 &&
                actualIndex >= 0 &&
                Math.abs(predictedIndex - actualIndex) == 1;
    }
}
