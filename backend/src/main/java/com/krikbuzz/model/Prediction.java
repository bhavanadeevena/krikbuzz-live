package com.krikbuzz.model;
import jakarta.persistence.*;
@Entity @Table(name="predictions",uniqueConstraints=@UniqueConstraint(columnNames={"userId","matchId","innings","overNumber"}))
public class Prediction {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 public Long userId; public String matchId; public int innings,overNumber;
 public String bucket; public Integer points;
 public Prediction() {}
}
