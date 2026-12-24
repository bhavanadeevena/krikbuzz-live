package com.krikbuzz.service;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
public class CurrentUser {
 public static Long id(HttpServletRequest r){Object x=r.getAttribute("uid");if(x==null)throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Login required");return (Long)x;}
 public static String role(HttpServletRequest r){return (String)r.getAttribute("role");}
}
