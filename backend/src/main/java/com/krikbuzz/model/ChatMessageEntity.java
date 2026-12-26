package com.krikbuzz.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "chat_messages")
public class ChatMessageEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "match_id", nullable = false, length = 32)
    private String matchId = "demo";

    @Column
    private Long userId;

    @Column(nullable = false, length = 64)
    private String senderName;

    @Column(nullable = false, length = 4)
    private String senderInitials;

    @Column(nullable = false, length = 24)
    private String flair = "LIVE TALK";

    @Column(nullable = false, length = 500)
    private String message;

    @Column(nullable = false, length = 24)
    private String moderationStatus = "APPROVED";

    @Column(nullable = false)
    private int fireCount = 0;

    @Column(nullable = false)
    private int clapCount = 0;

    @Column(nullable = false)
    private int hundredCount = 0;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public String getMatchId() { return matchId; }
    public void setMatchId(String matchId) { this.matchId = matchId; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getSenderName() { return senderName; }
    public void setSenderName(String senderName) { this.senderName = senderName; }
    public String getSenderInitials() { return senderInitials; }
    public void setSenderInitials(String senderInitials) { this.senderInitials = senderInitials; }
    public String getFlair() { return flair; }
    public void setFlair(String flair) { this.flair = flair; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public String getModerationStatus() { return moderationStatus; }
    public void setModerationStatus(String moderationStatus) { this.moderationStatus = moderationStatus; }
    public int getFireCount() { return fireCount; }
    public void setFireCount(int fireCount) { this.fireCount = fireCount; }
    public int getClapCount() { return clapCount; }
    public void setClapCount(int clapCount) { this.clapCount = clapCount; }
    public int getHundredCount() { return hundredCount; }
    public void setHundredCount(int hundredCount) { this.hundredCount = hundredCount; }
    public Instant getCreatedAt() { return createdAt; }
}
