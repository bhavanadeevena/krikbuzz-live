
package com.krikbuzz.controller;

import com.krikbuzz.model.*;
import com.krikbuzz.repo.*;
import com.krikbuzz.security.JwtService;
import com.krikbuzz.service.*;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "*")
public class ApiController {

    private final UserRepository users;
    private final BallRepository balls;
    private final PredictionRepository predictions;
    private final ChatRepository chats;
    private final JwtService jwt;
    private final LiveService live;

    private final BCryptPasswordEncoder encoder =
            new BCryptPasswordEncoder();

    private final Map<Long, List<Long>> chatTimes =
            new ConcurrentHashMap<>();

    public ApiController(
            UserRepository u,
            BallRepository b,
            PredictionRepository p,
            ChatRepository c,
            JwtService j,
            LiveService l) {

        users = u;
        balls = b;
        predictions = p;
        chats = c;
        jwt = j;
        live = l;
    }

    // REQUEST MODELS

    record Signup(String email, String password, String name) {}

    record Login(String email, String password) {}


    // COMMON VALIDATION

    private void validateMatch(String id) {

        if (id == null || !live.isKnownMatch(id)) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Match not found"
            );
        }
    }


    private String getMatchStatus(String matchId) {

        Optional<Ball> latest =
                balls.findTopByMatchIdOrderBySeqDesc(matchId);

        if (latest.isEmpty()) {
            return "UPCOMING";
        }

        Ball last = latest.get();

        if (last.innings == 2 && isInningsComplete(last)) {
            return "COMPLETED";
        }

        if (last.innings == 1 && isInningsComplete(last)) {
            return "INNINGS_BREAK";
        }

        return "LIVE";
    }


    private boolean isInningsComplete(Ball ball) {

        if (ball == null) {
            return false;
        }

        int legalBalls =
                ball.overNumber * 6 + ball.ballInOver;

        if (ball.wickets >= 10 || legalBalls >= 120) {
            return true;
        }

        if (ball.innings == 2) {

            int firstScore = balls
                    .findTopByMatchIdAndInningsOrderBySeqDesc(
                            ball.matchId, 1
                    )
                    .map(first -> first.totalRuns)
                    .orElse(0);

            return ball.totalRuns > firstScore;
        }

        return false;
    }


    // HEALTH CHECK

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "ok");
    }


    // SIGN UP

    @PostMapping("/auth/signup")
    public Map<String, Object> signup(@RequestBody Signup x) {

        if (x == null ||
                x.email() == null ||
                x.email().isBlank() ||
                x.password() == null ||
                x.password().length() < 8 ||
                x.name() == null ||
                x.name().isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Enter a valid name, email and password of at least 8 characters"
            );
        }

        String emailAddress =
                x.email().trim().toLowerCase(Locale.ROOT);

        if (!emailAddress.matches(
                "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+$")) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Enter a valid email address"
            );
        }

        if (users.findByEmail(emailAddress).isPresent()) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Email already registered. Please log in."
            );
        }

        User u = new User();

        u.email = emailAddress;
        u.name = x.name().trim();
        u.password = encoder.encode(x.password());

        users.save(u);

        return auth(u);
    }


    // LOGIN

    @PostMapping("/auth/login")
    public Map<String, Object> login(@RequestBody Login x) {

        if (x == null ||
                x.email() == null ||
                x.email().isBlank() ||
                x.password() == null ||
                x.password().isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Email and password are required"
            );
        }

        String emailAddress =
                x.email().trim().toLowerCase(Locale.ROOT);

        User u = users.findByEmail(emailAddress)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.UNAUTHORIZED,
                                "Invalid email or password"
                        )
                );

        if (u.password == null ||
                !encoder.matches(x.password(), u.password)) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid email or password"
            );
        }

        return auth(u);
    }


    // GENERATE AUTH TOKEN

    private Map<String, Object> auth(User u) {

        return Map.of(
                "token",
                jwt.create(u.id, u.email, u.role.name()),

                "user",
                Map.of(
                        "id", u.id,
                        "email", u.email,
                        "name", u.name,
                        "role", u.role.name()
                )
        );
    }


    // MATCH LIST

    @GetMapping("/matches")
    public List<Map<String, Object>> matches() {

        String currentId = live.getCurrentMatchId();

        List<Map<String, Object>> result = new ArrayList<>();

        result.add(Map.of(
                "id", currentId,
                "name", "Krikbuzz Live Demo",
                "status", getMatchStatus(currentId),
                "format", "T20"
        ));

        if (!currentId.equals("demo")) {

            result.add(Map.of(
                    "id", "demo",
                    "name", "Krikbuzz Previous Demo",
                    "status", getMatchStatus("demo"),
                    "format", "T20"
            ));
        }

        return result;
    }


    @GetMapping("/matches/current")
    public Map<String, Object> currentMatch() {

        String id = live.getCurrentMatchId();

        return Map.of(
                "id", id,
                "name", "Krikbuzz Live Demo",
                "status", getMatchStatus(id),
                "format", "T20"
        );
    }


    // BALL-BY-BALL DATA

    @GetMapping("/matches/{id}/balls")
    public Map<String, Object> getBalls(
            @PathVariable String id,
            @RequestParam(defaultValue = "0") long since) {

        validateMatch(id);

        if (since < 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Sequence cannot be negative"
            );
        }

        return Map.of(
                "balls",
                balls.findByMatchIdAndSeqGreaterThanOrderBySeqAsc(
                        id, since
                )
        );
    }


    // SIMULATE MATCH - ADMIN ONLY

    @PostMapping("/matches/{id}/simulate")
    public Ball simulate(
            @PathVariable String id,
            HttpServletRequest r) {

        validateMatch(id);

        CurrentUser.id(r);

        if (!"ADMIN".equals(CurrentUser.role(r))) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Admin only"
            );
        }

        return live.createBall(id);
    }


    // SUBMIT PREDICTION

    @PostMapping("/matches/{id}/predictions")
    public Prediction predict(
            @PathVariable String id,
            @RequestBody Map<String, Object> body,
            HttpServletRequest r) {

        validateMatch(id);

        Long uid = CurrentUser.id(r);

        if (body == null ||
                !(body.get("innings") instanceof Number) ||
                !(body.get("over") instanceof Number) ||
                !(body.get("bucket") instanceof String)) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Valid innings, over and bucket are required"
            );
        }

        int innings =
                ((Number) body.get("innings")).intValue();

        int over =
                ((Number) body.get("over")).intValue();

        String bucket =
                (String) body.get("bucket");

        if (innings < 1 || innings > 2 ||
                over < 0 || over >= 20) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid innings or over"
            );
        }

        if (!Set.of("0-5", "6-10", "11+").contains(bucket)) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid prediction bucket"
            );
        }

        Optional<Ball> latestMatchBall =
                balls.findTopByMatchIdOrderBySeqDesc(id);

        if (latestMatchBall.isEmpty()) {

            if (innings != 1) {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "The first innings has not started yet"
                );
            }

        } else {

            Ball latest = latestMatchBall.get();

            if (latest.innings == 1) {

                boolean firstComplete =
                        isInningsComplete(latest);

                if (!firstComplete && innings != 1) {

                    throw new ResponseStatusException(
                            HttpStatus.CONFLICT,
                            "The first innings is still in progress"
                    );
                }

                if (firstComplete && innings != 2) {

                    throw new ResponseStatusException(
                            HttpStatus.CONFLICT,
                            "The first innings has ended"
                    );
                }

            } else if (latest.innings == 2) {

                if (isInningsComplete(latest)) {

                    throw new ResponseStatusException(
                            HttpStatus.CONFLICT,
                            "The match is complete. Predictions are closed."
                    );
                }

                if (innings != 2) {

                    throw new ResponseStatusException(
                            HttpStatus.CONFLICT,
                            "The second innings is in progress"
                    );
                }
            }
        }

        // A prediction is allowed only before the selected over starts.

        Optional<Ball> latestInningsBall =
                balls.findTopByMatchIdAndInningsOrderBySeqDesc(
                        id, innings
                );

        if (latestInningsBall.isPresent() &&
                latestInningsBall.get().overNumber >= over) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "That over has already started"
            );
        }

        if (predictions
                .findByUserIdAndMatchIdAndInningsAndOverNumber(
                        uid, id, innings, over
                ).isPresent()) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Prediction already submitted for this over"
            );
        }

        Prediction p = new Prediction();

        p.userId = uid;
        p.matchId = id;
        p.innings = innings;
        p.overNumber = over;
        p.bucket = bucket;

        return predictions.save(p);
    }


    // LEADERBOARD

    @GetMapping("/matches/{id}/leaderboard")
    public List<Map<String, Object>> leaderboard(
            @PathVariable String id) {

        validateMatch(id);

        Map<Long, Integer> score = new HashMap<>();

        for (Prediction p : predictions.findByMatchId(id)) {

            score.merge(
                    p.userId,
                    p.points == null ? 0 : p.points,
                    Integer::sum
            );
        }

        return score.entrySet()
                .stream()
                .sorted(
                        Map.Entry.<Long, Integer>comparingByValue()
                                .reversed()
                )
                .map(e -> {

                    Map<String, Object> row =
                            new LinkedHashMap<>();

                    row.put("userId", e.getKey());

                    String playerName = users.findById(e.getKey())
                            .map(u -> u.name)
                            .orElse("Fan");

                    row.put("name", playerName);
                    row.put("points", e.getValue());

                    return row;
                })
                .toList();
    }


    // FAN CHAT

    @PostMapping("/matches/{id}/chat")
    public ChatMessage chat(
            @PathVariable String id,
            @RequestBody Map<String, String> body,
            HttpServletRequest r) {

        validateMatch(id);

        Long uid = CurrentUser.id(r);

        String message =
                body == null ? "" :
                body.getOrDefault("text", "").trim();

        if (message.isBlank() || message.length() > 500) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Message must be 1-500 characters"
            );
        }

        long now = System.currentTimeMillis();

        List<Long> times =
                chatTimes.computeIfAbsent(
                        uid,
                        k -> new CopyOnWriteArrayList<>()
                );

        times.removeIf(t -> now - t >= 10000);

        if (times.size() >= 5) {

            throw new ResponseStatusException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Maximum 5 messages per 10 seconds"
            );
        }

        if (message.matches(
                "(?i).*(\\b(idiot|stupid|abuseword)\\b).*")) {

            throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "Message blocked by moderation"
            );
        }

        times.add(now);

        User u = users.findById(uid)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.UNAUTHORIZED,
                                "User not found"
                        )
                );

        ChatMessage m = new ChatMessage();

        m.matchId = id;
        m.userId = uid;
        m.userName = u.name;
        m.text = message;

        return chats.save(m);
    }


    // ASK MATCH

    @PostMapping("/matches/{id}/ask")
    public Map<String, String> ask(
            @PathVariable String id,
            @RequestBody Map<String, String> body) {

        validateMatch(id);

        String question =
                body == null ? "" :
                body.getOrDefault("question", "").trim();

        if (question.isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Please enter a question"
            );
        }

        String q = question.toLowerCase(Locale.ROOT);

        List<Ball> all =
                balls.findByMatchIdOrderBySeqAsc(id);

        if (all.isEmpty()) {

            return Map.of(
                    "answer",
                    "There is not enough match data to answer that yet."
            );
        }

        Ball last = all.get(all.size() - 1);

        if (q.contains("score") || q.contains("runs")) {

            return Map.of(
                    "answer",
                    "The stored demo score is "
                            + last.totalRuns
                            + "/"
                            + last.wickets
                            + " after "
                            + last.overNumber
                            + "."
                            + last.ballInOver
                            + " overs."
            );
        }

        if (q.contains("wicket")) {

            return Map.of(
                    "answer",
                    "The stored match data shows "
                            + last.wickets
                            + " wickets."
            );
        }

        return Map.of(
                "answer",
                "I can currently answer questions about the stored score, runs and wickets. I won't guess beyond the available match data."
        );
    }
}
