package com.krikbuzz.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "match_states")
public class MatchStateEntity {

    @Id
    private Long id = 1L;

    @Column(nullable = false, unique = true, length = 32)
    private String matchId = "demo";

    @Column(nullable = false)
    private int nextSeq = 1;

    @Column(nullable = false)
    private String matchTitle = "MATCH CENTRE · T20 FINAL";

    @Column(nullable = false)
    private String venue = "Harbour Ground";

    @Column(nullable = false)
    private String battingTeam = "Mumbai Comets";

    @Column(nullable = false)
    private String battingShort = "MC";

    @Column(nullable = false)
    private String bowlingTeam = "Harbour Hawks";

    @Column(nullable = false)
    private String bowlingShort = "HH";

    @Column(nullable = false)
    private int runs = 156;

    @Column(nullable = false)
    private int wickets = 4;

    @Column(nullable = false)
    private int ballsBowled = 96; // 16.0 overs

    @Column(nullable = false)
    private int target = 193;

    @Column(nullable = false)
    private int partnershipRuns = 42;

    @Column(nullable = false)
    private int partnershipBalls = 23;

    @Column(nullable = false)
    private String strikerName = "A. Nair";

    @Column(nullable = false)
    private int strikerRuns = 34;

    @Column(nullable = false)
    private int strikerBalls = 22;

    @Column(nullable = false)
    private String nonStrikerName = "R. Mehra";

    @Column(nullable = false)
    private int nonStrikerRuns = 25;

    @Column(nullable = false)
    private int nonStrikerBalls = 17;

    @Column(nullable = false)
    private String bowlerName = "V. Kulkarni";

    @Column(nullable = false)
    private int winProbability = 62;

    @Column(nullable = false)
    private String status = "LIVE";

    @Column(nullable = false)
    private int cycleNumber = 1;

    @Column(nullable = false)
    private int currentOverRuns = 0;

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getMatchId() { return matchId; }
    public void setMatchId(String matchId) { this.matchId = matchId; }
    public int getNextSeq() { return nextSeq; }
    public void setNextSeq(int nextSeq) { this.nextSeq = nextSeq; }
    public String getMatchTitle() { return matchTitle; }
    public void setMatchTitle(String matchTitle) { this.matchTitle = matchTitle; }
    public String getVenue() { return venue; }
    public void setVenue(String venue) { this.venue = venue; }
    public String getBattingTeam() { return battingTeam; }
    public void setBattingTeam(String battingTeam) { this.battingTeam = battingTeam; }
    public String getBattingShort() { return battingShort; }
    public void setBattingShort(String battingShort) { this.battingShort = battingShort; }
    public String getBowlingTeam() { return bowlingTeam; }
    public void setBowlingTeam(String bowlingTeam) { this.bowlingTeam = bowlingTeam; }
    public String getBowlingShort() { return bowlingShort; }
    public void setBowlingShort(String bowlingShort) { this.bowlingShort = bowlingShort; }
    public int getRuns() { return runs; }
    public void setRuns(int runs) { this.runs = runs; }
    public int getWickets() { return wickets; }
    public void setWickets(int wickets) { this.wickets = wickets; }
    public int getBallsBowled() { return ballsBowled; }
    public void setBallsBowled(int ballsBowled) { this.ballsBowled = ballsBowled; }
    public int getTarget() { return target; }
    public void setTarget(int target) { this.target = target; }
    public int getPartnershipRuns() { return partnershipRuns; }
    public void setPartnershipRuns(int partnershipRuns) { this.partnershipRuns = partnershipRuns; }
    public int getPartnershipBalls() { return partnershipBalls; }
    public void setPartnershipBalls(int partnershipBalls) { this.partnershipBalls = partnershipBalls; }
    public String getStrikerName() { return strikerName; }
    public void setStrikerName(String strikerName) { this.strikerName = strikerName; }
    public int getStrikerRuns() { return strikerRuns; }
    public void setStrikerRuns(int strikerRuns) { this.strikerRuns = strikerRuns; }
    public int getStrikerBalls() { return strikerBalls; }
    public void setStrikerBalls(int strikerBalls) { this.strikerBalls = strikerBalls; }
    public String getNonStrikerName() { return nonStrikerName; }
    public void setNonStrikerName(String nonStrikerName) { this.nonStrikerName = nonStrikerName; }
    public int getNonStrikerRuns() { return nonStrikerRuns; }
    public void setNonStrikerRuns(int nonStrikerRuns) { this.nonStrikerRuns = nonStrikerRuns; }
    public int getNonStrikerBalls() { return nonStrikerBalls; }
    public void setNonStrikerBalls(int nonStrikerBalls) { this.nonStrikerBalls = nonStrikerBalls; }
    public String getBowlerName() { return bowlerName; }
    public void setBowlerName(String bowlerName) { this.bowlerName = bowlerName; }
    public int getWinProbability() { return winProbability; }
    public void setWinProbability(int winProbability) { this.winProbability = winProbability; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public int getCycleNumber() { return cycleNumber; }
    public void setCycleNumber(int cycleNumber) { this.cycleNumber = cycleNumber; }
    public int getCurrentOverRuns() { return currentOverRuns; }
    public void setCurrentOverRuns(int currentOverRuns) { this.currentOverRuns = currentOverRuns; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
