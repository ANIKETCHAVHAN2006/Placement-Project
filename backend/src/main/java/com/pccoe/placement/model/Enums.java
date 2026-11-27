package com.pccoe.placement.model;

/** All domain enums in one place. */
public final class Enums {
    private Enums() {}

    public enum Role { STUDENT, ADMIN, COORDINATOR, RECRUITER }

    public enum JobType { FULL_TIME, INTERNSHIP, INTERNSHIP_PPO, APPRENTICESHIP }

    public enum InternshipSeason { SUMMER, WINTER, OTHER }

    public enum WorkMode { ON_SITE, HYBRID, REMOTE }

    /** Lifecycle of an opportunity as managed by the placement cell. */
    public enum OpportunityStatus { DRAFT, SCHEDULED, PUBLISHED, CLOSED, ARCHIVED }

    public enum ApplicationStatus {
        REGISTERED, SHORTLISTED, TEST, TECHNICAL_INTERVIEW, HR_INTERVIEW,
        SELECTED, REJECTED, WAITLISTED, JOINED
    }

    public enum PlacementStatus { NOT_PLACED, PLACED, INTERNSHIP, HIGHER_STUDIES, OPTED_OUT }

    public enum DocumentCategory { RESUME, ACADEMIC, OTHER }

    public enum VerificationStatus { PENDING, VERIFIED, REJECTED }

    public enum NotificationType {
        NEW_OPPORTUNITY, NEW_INTERNSHIP, DEADLINE, TEST_SCHEDULED, INTERVIEW_SCHEDULED,
        SHORTLISTED, SELECTED, REJECTED, JOINING, ANNOUNCEMENT, STATUS_UPDATE, OFFER, DEBARMENT, HELPDESK
    }

    public enum ImportSource { EMAIL, WHATSAPP, MANUAL_PASTE }

    /** AI Extracted -> Pending Verification -> Verified -> Published (or Rejected). Never auto-published. */
    public enum ImportStatus { AI_EXTRACTED, PENDING_VERIFICATION, VERIFIED, PUBLISHED, REJECTED }

    public enum OpportunitySource { MANUAL, EMAIL, WHATSAPP, RECRUITER }

    /** Company account: verify work email -> placement cell approves -> active. */
    public enum RecruiterStatus { PENDING_EMAIL, PENDING_APPROVAL, APPROVED, REJECTED, DISABLED }

    /** Offer categories used by the placement policy, lowest first. */
    public enum OfferTier { REGULAR, DREAM, SUPER_DREAM }

    /** PENDING -> ACCEPTED / DECLINED / EXPIRED (no answer by the deadline) / REVOKED (by the placement cell). */
    public enum OfferStatus { PENDING, ACCEPTED, DECLINED, EXPIRED, REVOKED }
}
