package com.krikbuzz.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(
    name = "predictions",
    uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "match_id", "cycle_number", "innings", "over_number", "market"})
)
public class PredictionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private UserEntity user;

    @Column(name = "match_id", nullable = false, length = 32)
    private String matchId = "demo";

    @Column(name = "cycle_number", nullable = false)
    private int cycleNumber;

    @Column(nullable = false)
    private int innings = 1;

    @Column(name = "over_number", nullable = false)
    private int overNumber = 1;

    @Column(nullable = false, length = 64)
    private String market;

    @Column(nullable = false, length = 64)
    private String pickedOption;

    @Column(nullable = false)
    private boolean resolved = false;

    @Column(nullable = false)
    private boolean won = false;

    @Column(nullable = false)
    private int pointsAwarded = 0;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public UserEntity getUser() { return user; }
    public void setUser(UserEntity user) { this.user = user; }
    public String getMatchId() { return matchId; }
    public void setMatchId(String matchId) { this.matchId = matchId; }
    public int getCycleNumber() { return cycleNumber; }
    public void setCycleNumber(int cycleNumber) { this.cycleNumber = cycleNumber; }
    public int getInnings() { return innings; }
    public void setInnings(int innings) { this.innings = innings; }
    public int getOverNumber() { return overNumber; }
    public void setOverNumber(int overNumber) { this.overNumber = overNumber; }
    public String getMarket() { return market; }
    public void setMarket(String market) { this.market = market; }
    public String getPickedOption() { return pickedOption; }
    public void setPickedOption(String pickedOption) { this.pickedOption = pickedOption; }
    public boolean isResolved() { return resolved; }
    public void setResolved(boolean resolved) { this.resolved = resolved; }
    public boolean isWon() { return won; }
    public void setWon(boolean won) { this.won = won; }
    public int getPointsAwarded() { return pointsAwarded; }
    public void setPointsAwarded(int pointsAwarded) { this.pointsAwarded = pointsAwarded; }
    public Instant getCreatedAt() { return createdAt; }
}
