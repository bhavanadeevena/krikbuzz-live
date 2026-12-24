package com.krikbuzz.repo;
import com.krikbuzz.model.ChatMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface ChatRepository extends JpaRepository<ChatMessage,Long> { List<ChatMessage> findTop100ByMatchIdOrderByIdDesc(String matchId); }
