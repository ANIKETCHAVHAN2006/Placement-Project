-- Change 2: daily email summary and the email budget.
-- Students choose instant email or a daily summary for non-urgent topics (default: summary).
ALTER TABLE notification_preferences ADD COLUMN email_digest BIT NOT NULL DEFAULT 1;
-- Notifications waiting for the daily summary (DIGEST) or already summarised (DIGESTED).
ALTER TABLE notifications ADD COLUMN email_state VARCHAR(16);
CREATE INDEX idx_notifications_email_state ON notifications (email_state);
-- Every email sent, to stay under the mail provider's rolling 24-hour limit.
CREATE TABLE email_log (
    id BIGINT NOT NULL AUTO_INCREMENT,
    sent_at DATETIME(6) NOT NULL,
    kind VARCHAR(20) NOT NULL,
    PRIMARY KEY (id)
) ENGINE=InnoDB;
CREATE INDEX idx_email_log_sent ON email_log (sent_at);
