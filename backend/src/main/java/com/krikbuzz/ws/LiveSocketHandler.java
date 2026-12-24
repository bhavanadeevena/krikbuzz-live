package com.krikbuzz.ws;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.krikbuzz.model.Ball;
import com.krikbuzz.repo.BallRepository;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import java.net.URI;
import java.util.*;
import java.util.concurrent.*;

@Component
public class LiveSocketHandler extends TextWebSocketHandler {
 private final Set<WebSocketSession> sessions=ConcurrentHashMap.newKeySet();
 private final BallRepository balls; private final ObjectMapper mapper=new ObjectMapper().findAndRegisterModules();
 public LiveSocketHandler(BallRepository b){balls=b;}
 public void afterConnectionEstablished(WebSocketSession s)throws Exception{
  sessions.add(s); Map<String,String> q=query(s.getUri());
  String match=q.getOrDefault("matchId","demo"); long since=Long.parseLong(q.getOrDefault("since","0"));
  // Replay is sent synchronously before this session receives subsequent live broadcasts.
  synchronized(s) { for(Ball b:balls.findByMatchIdAndSeqGreaterThanOrderBySeqAsc(match,since)) send(s,b); }
 }
 public void afterConnectionClosed(WebSocketSession s,CloseStatus status){sessions.remove(s);}
 public void broadcast(Ball b){
  for(WebSocketSession s:sessions) if(s.isOpen() && query(s.getUri()).getOrDefault("matchId","demo").equals(b.matchId))
   try { synchronized(s){send(s,b);} } catch(Exception e){try{s.close();}catch(Exception ignored){} sessions.remove(s);}
 }
 private void send(WebSocketSession s,Ball b)throws Exception {
  Map<String,Object> m=new LinkedHashMap<>();m.put("type","ball");m.put("seq",b.seq);m.put("ball",b);
  s.sendMessage(new TextMessage(mapper.writeValueAsString(m)));
 }
 private Map<String,String> query(URI u){Map<String,String> m=new HashMap<>();if(u!=null&&u.getQuery()!=null)for(String p:u.getQuery().split("&")){String[] a=p.split("=",2);if(a.length==2)m.put(a[0],a[1]);}return m;}
}
