package com.pccoe.placement.importing;

import java.time.LocalDateTime;

/**
 * Turns an unstructured placement message into structured fields.
 * MVP: {@link RuleBasedNoticeExtractor} (regular expressions, runs offline).
 * Phase 2: add an LLM-backed implementation (e.g. Claude API with a JSON schema) and mark it @Primary.
 * Whatever the implementation, output always goes to admin review - it is never published directly.
 */
public interface NoticeExtractor {
    record Extraction(ExtractedNotice notice, double confidence) {}

    /**
     * @param subject    email subject or null
     * @param text       message body (plain text)
     * @param receivedAt used to resolve relative dates such as "tomorrow"
     */
    Extraction extract(String subject, String text, LocalDateTime receivedAt);

    String name();
}
