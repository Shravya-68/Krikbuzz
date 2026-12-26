package com.krikbuzz.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(
    name = "deliveries",
    uniqueConstraints = @UniqueConstraint(columnNames = {"match_id", "seq"})
)
public class DeliveryEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "match_id", nullable = false, length = 32)
    private String matchId = "demo";

    @Column(nullable = false)
    private int seq;

    @Column(nullable = false)
    private int cycleNumber;

    @Column(nullable = false, length = 16)
    private String ballLabel;

    @Column(nullable = false)
    private int runs;

    @Column(nullable = false)
    private boolean wicket;

    @Column(nullable = false)
    private boolean boundary;

    @Column(nullable = false, length = 8)
    private String mark;

    @Column(nullable = false, length = 16)
    private String kind; // run | boundary | wicket

    @Column(nullable = false, length = 500)
    private String commentary;

    @Column(nullable = false)
    private boolean aiGenerated = true;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public String getMatchId() { return matchId; }
    public void setMatchId(String matchId) { this.matchId = matchId; }
    public int getSeq() { return seq; }
    public void setSeq(int seq) { this.seq = seq; }
    public int getCycleNumber() { return cycleNumber; }
    public void setCycleNumber(int cycleNumber) { this.cycleNumber = cycleNumber; }
    public String getBallLabel() { return ballLabel; }
    public void setBallLabel(String ballLabel) { this.ballLabel = ballLabel; }
    public int getRuns() { return runs; }
    public void setRuns(int runs) { this.runs = runs; }
    public boolean isWicket() { return wicket; }
    public void setWicket(boolean wicket) { this.wicket = wicket; }
    public boolean isBoundary() { return boundary; }
    public void setBoundary(boolean boundary) { this.boundary = boundary; }
    public String getMark() { return mark; }
    public void setMark(String mark) { this.mark = mark; }
    public String getKind() { return kind; }
    public void setKind(String kind) { this.kind = kind; }
    public String getCommentary() { return commentary; }
    public void setCommentary(String commentary) { this.commentary = commentary; }
    public boolean isAiGenerated() { return aiGenerated; }
    public void setAiGenerated(boolean aiGenerated) { this.aiGenerated = aiGenerated; }
    public Instant getCreatedAt() { return createdAt; }
}
