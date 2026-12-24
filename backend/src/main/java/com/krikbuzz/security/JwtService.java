package com.krikbuzz.security;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
@Service
public class JwtService {
 private final SecretKey key;
 public JwtService(@Value("${app.jwt-secret}") String secret) {
  String s=secret.length()<32 ? (secret+"01234567890123456789012345678901").substring(0,32):secret;
  key=Keys.hmacShaKeyFor(s.getBytes(StandardCharsets.UTF_8));
 }
 public String create(Long id,String email,String role) {
  return Jwts.builder().subject(email).claim("uid",id).claim("role",role).issuedAt(new Date())
   .expiration(new Date(System.currentTimeMillis()+86400000)).signWith(key).compact();
 }
 public io.jsonwebtoken.Claims parse(String token) { return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload(); }
}
