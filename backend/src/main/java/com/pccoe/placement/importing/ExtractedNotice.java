package com.pccoe.placement.importing;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Structured fields pulled out of a raw placement message. Every field is optional and admin-editable. */
public class ExtractedNotice {
    /** NEW_DRIVE, DRIVE_UPDATE, SHORTLIST, SELECTION, EVENT, SCHOLARSHIP, VOLUNTEER, NOTICE */
    public String category;
    /** True when the headline reads like a reminder / update / postponement of an earlier notice. */
    public boolean updateHint;
    public String headline;
    /** Message body without greeting and signature - used for announcements and updates. */
    public String cleanedText;

    public String companyName;
    public String companyWebsite;
    public String industry;
    public String companyDescription;
    public String role;
    public String jobType;          // FULL_TIME, INTERNSHIP, INTERNSHIP_PPO, APPRENTICESHIP
    public String internshipSeason; // SUMMER, WINTER
    public String workMode;         // ON_SITE, HYBRID, REMOTE
    public Double packageLpa;       // lower bound when a range is given
    public Double packageMaxLpa;    // upper bound of a range
    public Double ppoPackageLpa;
    public Integer stipendPerMonth;
    public String duration;
    public Integer durationMonths;
    public String location;
    public Integer vacancies;
    public List<String> colleges = new ArrayList<>();
    public List<String> departments = new ArrayList<>();
    public List<String> courses = new ArrayList<>();
    public List<Integer> passoutYears = new ArrayList<>();
    public Double minCgpa;
    public Double minPercentage;
    public Integer maxBacklogs;
    public Boolean activeBacklogsAllowed;
    public boolean unplacedOnly;
    public String genderRestriction;
    public String bondDetails;
    public String eligibilityText;
    public String otherRequirements;
    public LocalDateTime driveDate;
    public LocalDateTime registrationDeadline;
    public LocalDateTime testDate;
    public LocalDateTime interviewDate;
    public LocalDateTime presentationDate;
    public String applicationLink;
    public String companyRegistrationLink;
    public List<String> otherLinks = new ArrayList<>();
    public String contactPerson;
    public String contactEmail;
    public String jobDescription;
    public String instructions;
    /** Names (and emails when given) from shortlist / selection lists. */
    public List<Person> people = new ArrayList<>();
    /** Field names the extractor was not confident about - highlighted in the review UI. */
    public List<String> lowConfidenceFields = new ArrayList<>();
    /** Things the reviewer should double-check (date typos, bonds, attachments...). */
    public List<String> warnings = new ArrayList<>();

    public static class Person {
        public String name;
        public String email;
        public String note;

        public Person() {}

        public Person(String name, String email, String note) {
            this.name = name;
            this.email = email;
            this.note = note;
        }
    }
}
