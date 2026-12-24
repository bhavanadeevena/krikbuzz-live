package com.krikbuzz.model;
import jakarta.persistence.*;
import java.time.Instant;
@Entity @Table(name="balls", uniqueConstraints=@UniqueConstraint(columnNames={"matchId","seq"}))
public class Ball {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 @Column(nullable=false) public String matchId;
 @Column(nullable=false) public long seq;
 public int innings, overNumber, ballInOver, runs, totalRuns, wickets;
 public boolean legal=true, wicket=false;
 public String batter, bowler, commentary;
 public Instant createdAt=Instant.now();
 public Ball() {}
}
