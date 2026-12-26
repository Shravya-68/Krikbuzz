-- Reference MySQL 8 Schema for Krikbuzz Live
-- Hibernate (ddl-auto=update) manages these tables automatically on startup.

CREATE TABLE IF NOT EXISTS users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(32) NOT NULL UNIQUE,
    display_name VARCHAR(64) NOT NULL,
    email VARCHAR(120) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(16) NOT NULL DEFAULT 'FAN',
    points INT NOT NULL DEFAULT 100,
    correct_calls INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS match_states (
    id BIGINT PRIMARY KEY,
    match_id VARCHAR(32) NOT NULL UNIQUE,
    next_seq INT NOT NULL DEFAULT 1,
    match_title VARCHAR(255) NOT NULL,
    venue VARCHAR(255) NOT NULL,
    batting_team VARCHAR(255) NOT NULL,
    batting_short VARCHAR(255) NOT NULL,
    bowling_team VARCHAR(255) NOT NULL,
    bowling_short VARCHAR(255) NOT NULL,
    runs INT NOT NULL,
    wickets INT NOT NULL,
    balls_bowled INT NOT NULL,
    target INT NOT NULL,
    partnership_runs INT NOT NULL,
    partnership_balls INT NOT NULL,
    striker_name VARCHAR(255) NOT NULL,
    striker_runs INT NOT NULL,
    striker_balls INT NOT NULL,
    non_striker_name VARCHAR(255) NOT NULL,
    non_striker_runs INT NOT NULL,
    non_striker_balls INT NOT NULL,
    bowler_name VARCHAR(255) NOT NULL,
    win_probability INT NOT NULL,
    status VARCHAR(255) NOT NULL,
    cycle_number INT NOT NULL,
    current_over_runs INT NOT NULL DEFAULT 0,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS deliveries (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    match_id VARCHAR(32) NOT NULL,
    seq INT NOT NULL,
    cycle_number INT NOT NULL,
    ball_label VARCHAR(16) NOT NULL,
    runs INT NOT NULL,
    wicket BOOLEAN NOT NULL,
    boundary BOOLEAN NOT NULL,
    mark VARCHAR(8) NOT NULL,
    kind VARCHAR(16) NOT NULL,
    commentary VARCHAR(500) NOT NULL,
    ai_generated BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_deliveries_match_seq UNIQUE (match_id, seq)
);

CREATE TABLE IF NOT EXISTS predictions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    match_id VARCHAR(32) NOT NULL,
    cycle_number INT NOT NULL,
    innings INT NOT NULL DEFAULT 1,
    over_number INT NOT NULL DEFAULT 1,
    market VARCHAR(64) NOT NULL,
    picked_option VARCHAR(64) NOT NULL,
    resolved BOOLEAN NOT NULL DEFAULT FALSE,
    won BOOLEAN NOT NULL DEFAULT FALSE,
    points_awarded INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_user_match_cycle_innings_over_market UNIQUE (user_id, match_id, cycle_number, innings, over_number, market),
    CONSTRAINT fk_predictions_user FOREIGN KEY (user_id) REFERENCES users (id)
);

CREATE TABLE IF NOT EXISTS chat_messages (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    match_id VARCHAR(32) NOT NULL DEFAULT 'demo',
    user_id BIGINT NULL,
    sender_name VARCHAR(64) NOT NULL,
    sender_initials VARCHAR(4) NOT NULL,
    flair VARCHAR(24) NOT NULL,
    message VARCHAR(500) NOT NULL,
    moderation_status VARCHAR(24) NOT NULL DEFAULT 'APPROVED',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
