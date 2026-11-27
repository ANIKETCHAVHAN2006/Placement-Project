package com.pccoe.placement.importing;

import com.pccoe.placement.importing.ExtractedNotice.Person;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Month;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Offline, rule-based extractor tuned for campus placement-cell messages (WhatsApp / email), e.g.
 * "*X Recruitment Drive for BE/BTech (E&TC, Mechanical) 2026 and 2027 Batch || Only unplaced students || CTC: 3.6 LPA ...*".
 * The greeting and signature are stripped first, the message is classified, then fields are pulled out.
 */
@Component
public class RuleBasedNoticeExtractor implements NoticeExtractor {

    private static final int F = Pattern.CASE_INSENSITIVE | Pattern.MULTILINE | Pattern.UNICODE_CASE;

    // ------------------------------------------------------------------ vocabularies
    static final Map<String, List<String>> DEPARTMENTS = new LinkedHashMap<>();
    static {
        DEPARTMENTS.put("Computer Engineering", List.of("\\bcs\\b(?!\\s*-?\\s*ai\\s*&\\s*ds)", "\\bcse\\b", "computer", "\\bcomp\\b", "\\bcs-?aiml\\b", "\\baiml\\b", "\\bcs-?ai\\b(?!\\s*&)", "cs-?regional"));
        DEPARTMENTS.put("Information Technology", List.of("(?-i:\\bIT\\b)", "information technology"));
        DEPARTMENTS.put("Electronics & Telecommunication", List.of("e\\s*&\\s*tc", "\\bentc\\b", "\\bextc\\b", "electronics", "telecommunication"));
        DEPARTMENTS.put("Mechanical Engineering", List.of("\\bmech"));
        DEPARTMENTS.put("Civil Engineering", List.of("\\bcivil\\b"));
        DEPARTMENTS.put("Electrical Engineering", List.of("\\belectrical\\b"));
        DEPARTMENTS.put("Artificial Intelligence & Data Science", List.of("ai\\s*&\\s*ds", "\\baids\\b", "data science"));
        DEPARTMENTS.put("Automobile Engineering", List.of("automobile"));
        DEPARTMENTS.put("Production Engineering", List.of("\\bproduction\\b"));
    }
    private static final String DEGREE = "(?:B\\.?\\s?E\\.?|B\\.?\\s?Tech\\.?|M\\.?\\s?E\\.?|M\\.?\\s?Tech\\.?|MCA|UG|PG)";

    private static final String MONTHS = "jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?";
    private static final String TIME = "(?:\\s*(?:\\([a-z]+\\))?\\s*(?:at|,|by|before|till|until|upto|from)?\\s*(\\d{1,2})(?:[:.](\\d{2}))?\\s*(am|pm|a\\.m\\.?|p\\.m\\.?)?)?";
    private static final String TIME_FIRST = "(\\d{1,2})(?:[:.](\\d{2}))?\\s*(am|pm|a\\.m\\.?|p\\.m\\.?)\\s*(?:on\\s*|,\\s*)?";
    /** 15 October 2026 | 15th Oct, 2026 | October 15, 2026 | 15/10/2026 | 15-10-2026 | 2026-10-15 | tomorrow | today */
    private static final String DATE = "(?:(\\d{1,2})(?:st|nd|rd|th)?\\s*(?:of\\s+)?(" + MONTHS + ")[a-z]*\\.?,?\\s*(\\d{4})?"
            + "|(" + MONTHS + ")[a-z]*\\.?\\s+(\\d{1,2})(?:st|nd|rd|th)?,?\\s*(\\d{4})?"
            + "|(\\d{1,2})\\s*[/.-]\\s*(\\d{1,2})\\s*[/.-]\\s*(\\d{4}|\\d{2}(?!\\d))"
            + "|(\\d{4})-(\\d{2})-(\\d{2})"
            + "|(tomorrow|today))";

    @Override
    public String name() {
        return "rule-based-v2";
    }

    // ------------------------------------------------------------------ cleaning

    /** Strips numbering, greeting and signature; normalises separators. Returns [headline, body]. */
    static String[] clean(String subject, String raw) {
        String t = raw == null ? "" : raw.replace("\r", "");
        t = t.replaceFirst("^\\s*\\d{1,3}\\)\\s*", "");
        // signature
        Matcher sig = Pattern.compile("(?im)^[ \\t*]*(?:best regards|thanks and regards|thanks & regards|warm regards|kind regards|regards)\\b").matcher(t);
        if (sig.find()) t = t.substring(0, sig.start());
        String headline = null;
        Matcher h = Pattern.compile("^\\s*\\*([^*]{8,})\\*").matcher(t);
        if (h.find()) {
            headline = h.group(1).trim();
            t = t.substring(h.end());
        }
        // greeting lines
        t = t.replaceAll("(?im)^[ \\t*]*greetings from[^\\n]*$", "");
        if (headline != null && headline.toLowerCase(Locale.ROOT).startsWith("greetings from")) headline = null;
        t = normalise(t);
        if (headline == null) {
            headline = subject != null && !subject.isBlank() ? subject.trim()
                    : Arrays.stream(t.split("\n")).map(String::trim).filter(s -> s.length() > 3).findFirst().orElse("");
            if (headline.length() > 220) headline = headline.substring(0, 220) + "…";
        }
        headline = normalise(headline).replace("\n", " ").trim();
        String body = t.replaceAll("[ \\t]+\\n", "\n").replaceAll("\\n{3,}", "\n\n").trim();
        return new String[]{headline, body};
    }

    private static String normalise(String s) {
        return s.replace('\u00A0', ' ')
                .replaceAll("\\s+II\\s+", " || ")
                .replaceAll("(?i)\\b(?:today|tomorrow)\\s*\\(\\s*(\\d{1,2}\\s*[-/.]\\s*\\d{1,2}\\s*[-/.]\\s*\\d{2,4})\\s*\\)", "$1")
                .replace("*", "");
    }

    // ------------------------------------------------------------------ classification

    static String classify(String headline, String body) {
        String h = headline.toLowerCase(Locale.ROOT);
        String start = (h + " " + body.substring(0, Math.min(body.length(), 400))).toLowerCase(Locale.ROOT);
        if (h.matches(".*(should not participate|not allowed to participate|without (the )?prior permission|malpractice|disciplin|debarred).*")
                && !h.matches(".*\\b(drive|recruitment)\\b.*apply.*")) return "NOTICE";
        if (h.contains("congratulation") && h.matches(".*(select|placed|offer).*")) return "SELECTION";
        if (start.contains("volunteer")) return "VOLUNTEER";
        if (h.contains("scholarship")) return "SCHOLARSHIP";
        if (h.matches(".*\\b(list of|has shortlisted|shortlisted (students|candidates|teams)|(students|candidates|teams) shortlisted)\\b.*")
                && !h.matches(".*\\bwill be shortlisted\\b.*")
                && !h.matches(".*\\b(ctc|lpa|stipend|apply|last date|deadline to register|registration link)\\b.*")) return "SHORTLIST";
        if (h.matches(".*(orientation|session|webinar|seminar|workshop|hackathon|challenge|competition|techgium|sparkle|quiz).*")
                && !h.matches(".*(recruitment drive|internship drive|campus drive).*")) return "EVENT";
        if (h.matches(".*(drive|recruitment|hiring|internship|apprentice|job opening|vacanc|ctc|lpa|stipend|registration link|campus opportunity|opportunity with).*")) return "NEW_DRIVE";
        return "NOTICE";
    }

    static boolean isUpdate(String headline) {
        return headline.toLowerCase(Locale.ROOT).matches(".*\\b(reminder|update|updated|postponed|rescheduled|preponed|corrected|"
                + "test instructions|test link|registration link for|registration invite|schedule of|deadline extended|extended|"
                + "require confirmation|confirmation|instructions|assessment link|now open|changed|change in)\\b.*");
    }

    // ------------------------------------------------------------------ main

    @Override
    public Extraction extract(String subject, String text, LocalDateTime receivedAt) {
        LocalDateTime ref = receivedAt == null ? LocalDateTime.now() : receivedAt;
        String[] hb = clean(subject, text);
        String headline = hb[0], body = hb[1];
        String all = headline + "\n" + body;
        String lower = all.toLowerCase(Locale.ROOT);
        ExtractedNotice n = new ExtractedNotice();
        n.headline = headline;
        n.cleanedText = body;
        n.category = classify(headline, body);
        n.updateHint = isUpdate(headline);
        boolean jobLike = n.category.equals("NEW_DRIVE") || n.category.equals("SELECTION");

        // ---- company
        n.companyName = company(headline, body);
        n.companyWebsite = firstGroup(body, "company\\s*website[ \\t]*[:\\-–][ \\t]*(\\S+)", "(?:^|\\s)(www\\.[\\w.-]+\\.[a-z]{2,})");
        n.industry = firstGroup(body, "(?:industry|domain|sector)[ \\t]*[:\\-–][ \\t]*([^\\n|]+)");
        n.companyDescription = firstGroup(body, "about\\s+[^\\n:]{2,60}:?[ \\t]*\\n+([^\\n]{40,600})");

        // ---- role / type
        n.role = firstGroup(all,
                "\\b(?:job\\s*role|roles?|designation|position|profile|job\\s*title)[ \\t]*[:\\-–][ \\t]*([^\\n|]+)");
        if (n.role != null) n.role = n.role.replaceAll("(?i)\\s*\\(?\\s*freshers?\\s*\\)?", "").replaceAll("\\s+", " ").trim();
        if (n.role != null && (n.role.contains("http") || n.role.length() > 120 || n.role.isBlank())) n.role = null;
        if (n.role == null && n.companyName != null) {
            String[] split = splitCompanyRole(n.companyName);
            if (split != null) { n.companyName = split[0]; n.role = split[1]; }
        }
        if (lower.contains("apprentice")) n.jobType = "APPRENTICESHIP";
        else if (lower.matches("(?s).*\\bintern(ship|s)?\\b.*") && !lower.matches("(?s).*employment type\\s*:\\s*full.*"))
            n.jobType = lower.matches("(?s).*\\bppo\\b.*|.*pre[- ]placement offer.*") ? "INTERNSHIP_PPO" : "INTERNSHIP";
        else n.jobType = "FULL_TIME";
        if (n.role == null && n.jobType.startsWith("INTERNSHIP") && jobLike) {
            n.role = "Intern";
            n.lowConfidenceFields.add("role");
        }
        if (Pattern.compile("summer\\s+intern", F).matcher(all).find()) n.internshipSeason = "SUMMER";
        else if (Pattern.compile("winter\\s+intern", F).matcher(all).find()) n.internshipSeason = "WINTER";
        if (lower.matches("(?s).*(work from home|remote|wfh).*") && !lower.contains("from home ii") && !lower.contains("test from home")) n.workMode = "REMOTE";
        else if (lower.contains("hybrid")) n.workMode = "HYBRID";
        else n.workMode = "ON_SITE";

        // ---- pay
        if (jobLike) {
            double[] range = salaryRange(all);
            if (range != null) {
                n.packageLpa = range[0];
                if (range[1] > range[0]) n.packageMaxLpa = range[1];
            }
            n.stipendPerMonth = stipend(all);
            n.ppoPackageLpa = ppo(all);
            if (n.ppoPackageLpa != null && n.jobType.equals("INTERNSHIP")) n.jobType = "INTERNSHIP_PPO";
            if (n.jobType.startsWith("INTERNSHIP") && n.packageLpa != null && n.ppoPackageLpa != null
                    && Math.abs(n.packageLpa - n.ppoPackageLpa) < 0.01) { n.packageLpa = null; n.packageMaxLpa = null; }
        }
        n.duration = sentence(firstGroup(all, "(?:internship\\s+)?duration[ \\t]*[:\\-–][ \\t]*([^\\n|]+)", "(\\d{1,2}\\s*months?)"));
        if (n.duration != null) {
            Matcher dm = Pattern.compile("(\\d{1,2})\\s*months?", F).matcher(n.duration);
            if (dm.find()) n.durationMonths = Integer.valueOf(dm.group(1));
        }

        n.location = sentence(firstGroup(all,
                "(?:job\\s*location|work\\s*location|location|place\\s*of\\s*posting|posting)[ \\t]*[:\\-–][ \\t]*([^\\n|]+)"));
        if (n.location != null) n.location = n.location.replaceAll("\\s*\\((?:in-office|on-?site|wfo)\\)", "").trim();
        String vac = firstGroup(all, "(?:vacanc(?:y|ies)|openings|no\\.?\\s*of\\s*positions)[ \\t]*[:\\-–]?[ \\t]*(\\d+)",
                "(\\d+)\\s*(?:vacanc(?:y|ies)|openings|positions)");
        if (vac != null) n.vacancies = Integer.valueOf(vac);

        // ---- eligibility
        n.departments.addAll(departments(all));
        n.colleges.addAll(colleges(all));
        n.passoutYears.addAll(years(all));
        if (Pattern.compile("\\bB\\.?\\s?E\\b|\\bB\\.?\\s?Tech\\b", F).matcher(all).find()) n.courses.add("B.E./B.Tech");
        if (Pattern.compile("\\bM\\.?\\s?E\\b\\.?(?!\\w)|\\bM\\.?\\s?Tech\\b", Pattern.MULTILINE).matcher(all).find()) n.courses.add("M.E./M.Tech");
        if (Pattern.compile("\\bMCA\\b", F).matcher(all).find()) n.courses.add("MCA");
        String cg = firstGroup(all, "(?:cgpa|cpi|sgpa|pointer)[^\\d\\n]{0,25}(\\d{1,2}(?:\\.\\d{1,2})?)", "(\\d(?:\\.\\d{1,2})?)\\s*(?:cgpa|cpi)");
        if (cg != null) { double v = Double.parseDouble(cg); if (v <= 10) n.minCgpa = v; }
        String pc = firstGroup(all, "(\\d{2}(?:\\.\\d{1,2})?)\\s*%\\s*(?:and above|or above|throughout|aggregate|in\\b)");
        if (pc != null) n.minPercentage = Double.valueOf(pc);
        if (Pattern.compile("no\\s+(?:active\\s+|live\\s+)?backlogs?", F).matcher(all).find()) {
            n.activeBacklogsAllowed = false;
            if (!Pattern.compile("no\\s+(?:active|live)\\s+backlogs?", F).matcher(all).find()) n.maxBacklogs = 0;
        }
        String bl = firstGroup(all, "(?:max(?:imum)?\\.?\\s*)?(\\d)\\s*backlogs?\\s*(?:allowed|permitted)");
        if (bl != null) n.maxBacklogs = Integer.valueOf(bl);
        n.unplacedOnly = Pattern.compile("only\\s+(?:for\\s+)?unplaced|unplaced\\s+students\\s+(?:only|can|should)", F).matcher(all).find();
        List<String> other = new ArrayList<>();
        if (n.unplacedOnly) other.add("Only unplaced students can apply.");
        if (Pattern.compile("(?:do not|don't|without)\\s+(?:have\\s+)?an?\\s+internship\\s+offer", F).matcher(all).find())
            other.add("Only students who do not already have an internship offer can apply.");
        if (Pattern.compile("only\\s+(?:for\\s+)?(?:the\\s+)?(?:female|girl)", F).matcher(all).find()) n.genderRestriction = "Female";
        else if (Pattern.compile("only\\s+(?:for\\s+)?(?:the\\s+)?(?:male|boy)s?\\b", F).matcher(all).find()) n.genderRestriction = "Male";
        List<String> bond = new ArrayList<>();
        // Bond terms: headline segments ("Bond Period: ...") or body lines that start with "Bond".
        Matcher bm = Pattern.compile("(bond\\s*(?:period|amount|duration|details|of|:)[^|\\n]{2,160})", F).matcher(headline);
        while (bm.find() && bond.size() < 3) bond.add(bm.group(1).trim());
        if (bond.isEmpty()) {
            Matcher bl2 = Pattern.compile("(?m)^[ \\t●•*-]*(bond\\b[^\\n]{3,200})", F).matcher(body);
            while (bl2.find() && bond.size() < 3) bond.add(bl2.group(1).trim());
        }
        if (!bond.isEmpty()) n.bondDetails = String.join("; ", bond);
        n.eligibilityText = firstGroup(body, "eligibility(?:\\s*criteria)?[ \\t]*[:\\-–][ \\t]*([^\\n]+)");
        if (n.eligibilityText != null) other.add(n.eligibilityText);
        if (!other.isEmpty()) n.otherRequirements = String.join(" ", other);

        // ---- dates
        n.driveDate = dateNear(all, ref, "(?:scheduled|conducted|held|will be held|is to be scheduled|drives?)\\s+(?:on|for)\\s*");
        n.registrationDeadline = dateNear(all, ref,
                "(?:last\\s*date|deadline|register|registration|apply|submit|fill\\s*the\\s*form)[^\\n|]{0,50}?(?:(?:before|by|on|till|until|is|:|-|–)\\s*)?");
        if (n.registrationDeadline == null) n.registrationDeadline = dateBefore(all, ref, "[^\\n]{0,40}?\\bdeadline\\b");
        n.testDate = dateNear(all, ref, "(?:aptitude|online|written|technical|physical)?\\s*(?:test|assessment|exam)[^\\n|]{0,40}?(?:on|date|:|-|–|scheduled(?:\\s+on)?)\\s*");
        n.interviewDate = dateNear(all, ref, "interviews?[^\\n|]{0,40}?(?:on|date|:|-|–|scheduled(?:\\s+on)?)\\s*");
        n.presentationDate = dateNear(all, ref, "(?:ppt|pre[- ]placement talk|presentation|orientation session|session)[^\\n|]{0,40}?(?:on|date|:|-|–|scheduled(?:\\s+on)?)\\s*");
        if (n.registrationDeadline != null && n.registrationDeadline.equals(n.testDate)) n.testDate = null;

        // ---- links & contact
        links(body, n);
        n.contactEmail = firstGroup(body, "([\\w.+-]+@[\\w-]+\\.[\\w.]+)");
        n.contactPerson = firstGroup(body,
                "contact\\s+((?:prof|dr|mr|ms|mrs)\\.?\\s*[A-Za-z][A-Za-z. ]{2,40}?\\s*[:(]?\\s*\\d{10}\\)?)",
                "(?:contact(?:\\s*person)?|coordinator|spoc)[ \\t]*[:\\-–][ \\t]*([^\\n|,]+)");
        if (n.contactPerson != null) n.contactPerson = n.contactPerson.replaceAll("\\s*:\\s*(\\d{10})", " ($1)").replace("((", "(").trim();
        String jd = firstGroup(body, "(?:job\\s*description|\\bjd\\b|responsibilities)[ \\t]*[:\\-–][ \\t]*([^\\n]+(?:\\n[^\\n]+){0,6})");
        n.jobDescription = jd;
        List<String> notes = new ArrayList<>();
        Matcher nm = Pattern.compile("(?im)^[ \\t]*(?:note|instructions?|important)[ \\t]*[:\\-–][ \\t]*([^\\n]+)").matcher(body);
        while (nm.find() && notes.size() < 4) notes.add(nm.group(1).trim());
        Matcher sm = Pattern.compile("(?im)^[ \\t]*(students (?:should|must|are requested)[^\\n]+)").matcher(body);
        while (sm.find() && notes.size() < 6) notes.add(sm.group(1).trim());
        if (!notes.isEmpty()) n.instructions = String.join("\n", notes);

        // ---- people (shortlists / selections / notices)
        if (n.category.equals("SHORTLIST") || n.category.equals("SELECTION") || n.category.equals("NOTICE")) n.people.addAll(people(body));
        // A "shortlist" whose list is only attached is effectively a schedule update for that drive.
        if (n.category.equals("SHORTLIST") && n.people.isEmpty()) n.category = "DRIVE_UPDATE";

        // ---- category-specific clean-up
        if (!jobLike) {
            n.packageLpa = null; n.packageMaxLpa = null; n.stipendPerMonth = null; n.ppoPackageLpa = null;
        }

        warnings(n, all, ref);
        double confidence = confidence(n);
        return new Extraction(n, Math.round(confidence * 100) / 100.0);
    }

    // ------------------------------------------------------------------ field helpers

    private static final Pattern COMPANY_SUFFIX = Pattern.compile("\\b(pvt\\.?|private|ltd\\.?|limited|llp|inc\\.?|corp\\.?)\\b", F);

    static String company(String headline, String body) {
        String label = firstGroup(body, "\\b(?:name of the company|company\\s*name|organi[sz]ation|recruiter)[ \\t]*[:\\-–][ \\t]*([^\\n|]+)");
        if (label != null) return tidyCompany(label);
        String h = headline.replaceAll("(?i)^(?:(?:very\\s+)?(?:urgent|important)(?:\\s*&\\s*important)?\\s*(?:reminder|update)?\\s*[:\\-]?\\s*"
                + "|(?:last\\s+|urgent\\s+)?reminder\\s*[:\\-]?\\s*|(?:very\\s+)?important\\s+update\\s+regarding\\s+|update\\s+regarding\\s+"
                + "|regarding\\s+|core\\s+company\\s+|test\\s+instructions\\s+for\\s+(?:the\\s+)?|company\\s+registration\\s+link\\s+for\\s+"
                + "|great\\s+opportunity\\s*:?\\s*)+", "").trim();
        String[] patterns = {
                "^(.+?)\\s+(?:recruitment|internship|apprenticeship|campus|hiring|placement|pool\\s+campus)\\s+drive",
                "^(.+?)\\s+(?:internship|recruitment)\\s+\\(",
                "\\b(?:interviews?|round)\\s+(?:of|for)\\s+(.+?)\\s+(?:recruitment|internship)\\s+drive",
                "selection\\s+(?:at|in|by)\\s+(.+?)(?:\\s+for\\b|\\s*[.|]|$)",
                "(?:shared|sent|conducted)\\s+by\\s+(.+?)\\s*:",
                "\\bfor\\s+(?!registration\\b)((?-i:[A-Z])[^|:]*?)\\s+(?:recruitment|internship|apprenticeship)\\s+drive",
                "opportunity\\s+with\\s+(.+?)(?:\\s*[|,(]|\\s+for\\b|$)",
                "(?:recruitment|selection|interview)\\s+process\\s+(?:for|of)\\s+(.+?)(?:\\s+(?:for|on|recruitment|internship)\\b|\\s*[|,]|$)",
                "^(.+?)\\s+(?:has\\s+shortlisted|shortlisted\\s+students|is\\s+(?:visiting|hiring|conducting|coming|recruiting))",
                "^([^:]{2,60}?)\\s*:\\s",
                "(?:job|internship|opportunit(?:y|ies))\\s+(?:in|at|with)\\s+(.+?)\\s+through",
                "(?:scholarship|session|program(?:me)?)\\s+(?:from|by)\\s+(.+?)(?:\\s+for\\b|\\s+through|\\s+focused|\\s*[,|]|$)",
                "\\bfor\\s+(.+?)\\s+(?:postponed|rescheduled)",
                "^(.+?)\\s+is\\s+visiting",
        };
        for (String p : patterns) {
            Matcher m = Pattern.compile(p, F).matcher(h);
            if (m.find()) {
                String c = tidyCompany(m.group(1));
                if (c != null) return c;
            }
        }
        String fromBody = firstGroup(body, "inform you (?:that|about)\\s+(?:the\\s+)?(?:core company\\s+)?(.+?)\\s+(?:recruitment|internship|apprenticeship)\\s+drive",
                "^\\s*([A-Z][\\w&.' ]{1,60}?)\\s+(?:is|are)\\s+(?:visiting|hiring|conducting|coming|recruiting|inviting|looking)");
        return fromBody == null ? null : tidyCompany(fromBody);
    }

    static String tidyCompany(String c) {
        if (c == null) return null;
        String s = c.replaceAll("[\"“”]", "").replaceAll("\\s+", " ").trim();
        s = s.replaceAll("(?i)^(?:the|a|an)\\s+", "").replaceAll("(?i)^(?:interviews?|tests?|results?|assessments?)\\s+(?:of|for)\\s+", "").replaceAll("(?i)\\s+(?:for|at|in)$", "").replaceAll("[.,;:!\\-–]+$", "").trim();
        s = s.replaceAll("(?i)\\s+(?:online|offline|virtual|physical|in[- ]person)(?:\\s*/\\s*(?:online|offline|virtual|physical|in[- ]person))*$", "").trim();
        if (s.length() < 2 || s.split(" ").length > 8) return null;
        if (s.toLowerCase(Locale.ROOT).matches(".*\\b(list|students|candidates|batch|greetings|today|tomorrow|please|this is|registration|be/btech|b\\.?tech)\\b.*")) return null;
        boolean camel = s.length() > 1 && Character.isLowerCase(s.charAt(0)) && Character.isUpperCase(s.charAt(1)); // nCircle, eClerx
        if (!Character.isUpperCase(s.codePointAt(0)) && !Character.isDigit(s.codePointAt(0)) && !camel) return null;
        return s;
    }

    private static final Set<String> ROLE_START = Set.of("software", "graduate", "associate", "trainee", "engineer", "analyst", "developer", "intern", "consultant", "get", "gets");

    /** "Capgemini Software Engineer" -> ["Capgemini", "Software Engineer"]. */
    static String[] splitCompanyRole(String c) {
        if (COMPANY_SUFFIX.matcher(c).find() || c.toLowerCase(Locale.ROOT).matches(".*\\b(technologies|technology|solutions|systems|services)\\b.*")) return null;
        String[] w = c.split(" ");
        for (int i = 1; i < w.length; i++) {
            if (ROLE_START.contains(w[i].toLowerCase(Locale.ROOT))) {
                return new String[]{String.join(" ", Arrays.copyOfRange(w, 0, i)), String.join(" ", Arrays.copyOfRange(w, i, w.length))};
            }
        }
        return null;
    }

    /** Departments named in branch spans ("(E&TC, Mechanical)", "Branch: ..."); "all branches" means any. */
    static List<String> departments(String text) {
        List<String> spans = new ArrayList<>();
        String[] spanPatterns = {
                DEGREE + "(?:\\s*/\\s*" + DEGREE + ")*[^()\\n|]{0,25}?\\(([^)]{2,160})\\)",
                "batch(?:es)?\\s*\\(([^)]{2,120})\\)",
                "(?:eligible\\s+)?branch(?:es)?[ \\t]*[:\\-–][ \\t]*([^\\n|]+)",
                "(?:eligible\\s+)?(?:streams?|disciplines?|departments?\\s+eligible)[ \\t]*[:\\-–][ \\t]*([^\\n|]+)",
                "pursuing\\s+([^\\n,.|]{2,60})",
                "(?:BE|B\\.?\\s?Tech)\\s*(?:/\\s*B\\.?\\s?Tech)?\\s+((?:mech|civil|e&tc|entc|cs|it|electrical)[\\w&/ ,]{0,40}?)\\s+20\\d\\d",
        };
        for (String p : spanPatterns) {
            Matcher m = Pattern.compile(p, F).matcher(text);
            while (m.find()) spans.add(m.group(1));
        }
        if (spans.stream().anyMatch(s -> s.toLowerCase(Locale.ROOT).matches(".*\\ball\\s+(branches|departments|streams|disciplines)\\b.*"))) return List.of();
        if (spans.isEmpty() && Pattern.compile("all\\s+(?:branches|departments|streams)", F).matcher(text).find()) return List.of();
        String scope = spans.isEmpty() ? text : String.join(" | ", spans);
        List<String> out = new ArrayList<>();
        for (var e : DEPARTMENTS.entrySet()) {
            if (spans.isEmpty() && (e.getKey().startsWith("Artificial") || e.getKey().startsWith("Production"))) continue; // too ambiguous in free text
            for (String p : e.getValue()) {
                if (Pattern.compile(p, F).matcher(scope).find()) { out.add(e.getKey()); break; }
            }
        }
        if (Pattern.compile("cs\\s*-\\s*ai\\s*&\\s*ds", F).matcher(scope).find() && !out.contains("Artificial Intelligence & Data Science"))
            out.add("Artificial Intelligence & Data Science");
        return out;
    }

    /** Colleges explicitly targeted. Venue mentions ("at PCCOE, Nigdi") and the group name PCET (= all) are ignored. */
    static List<String> colleges(String text) {
        String t = text.replaceAll("(?i)(?:at|from|in)\\s+(?:the\\s+)?PCCOE[ ,]*(?:,\\s*)?(?:nigdi|pune|campus|t&p|labs?|auditorium|seminar)[^\\n|]*", " ")
                .replaceAll("(?i)PCCOE\\s*,\\s*Nigdi", " ");
        String u = t.toUpperCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        if (Pattern.compile("PCCOE\\s*&\\s*R\\b|PCCOER\\b").matcher(u).find()) out.add("PCCOE&R");
        if (Pattern.compile("\\bPCCOE(?!\\s*&\\s*R\\b|R\\b)").matcher(u).find()) out.add("PCCOE");
        if (u.contains("NMIET")) out.add("NMIET");
        if (Pattern.compile("\\bNCER\\b").matcher(u).find()) out.add("NCER");
        if (Pattern.compile("\\bPCU\\b").matcher(u).find()) out.add("PCU");
        if (Pattern.compile("\\bPCET\\b").matcher(u).find() && out.size() <= 1 && !Pattern.compile("ONLY\\s+(?:FOR\\s+)?PCCOE").matcher(u).find()) return List.of();
        return out;
    }

    static List<Integer> years(String text) {
        Set<Integer> out = new LinkedHashSet<>();
        String list = "((?:20\\d\\d)(?:(?:\\s*(?:,|&|and|/|-))+\\s*(?:20)?\\d\\d)*)";
        Matcher m = Pattern.compile(list + "\\s*(?:batch|batches|pass[- ]?outs?|passing|graduat)", F).matcher(text);
        while (m.find()) addYears(m.group(1), out);
        m = Pattern.compile("(?:batch(?:es)?|pass[- ]?out(?:\\s*year)?|year of passing)[ \\t]*[:\\-–]?[ \\t]*" + list, F).matcher(text);
        while (m.find()) addYears(m.group(1), out);
        return new ArrayList<>(out);
    }

    private static void addYears(String s, Set<Integer> out) {
        Matcher y = Pattern.compile("20\\d\\d").matcher(s);
        while (y.find()) {
            int v = Integer.parseInt(y.group());
            if (v >= 2015 && v <= 2040) out.add(v);
        }
    }

    private static final Pattern AMOUNT_LPA = Pattern.compile(
            "(?:rs\\.?|inr|₹)?\\s*(\\d+(?:\\.\\d+)?)\\s*(?:lpa|lakhs?|lacs?|l\\.p\\.a\\.?)?\\s*(?:-|–|to)\\s*(?:rs\\.?|inr|₹)?\\s*(\\d+(?:\\.\\d+)?)\\s*(?:lpa|lakhs?|lacs?|l\\.p\\.a)"
                    + "|(?:rs\\.?|inr|₹)?\\s*(\\d+(?:\\.\\d+)?)\\s*(?:lpa|lakhs?|lacs?|l\\.p\\.a)", F);

    /** All annual-salary amounts in the text, ignoring PPO, stipend, scholarship, prize and income amounts. */
    private static final Pattern AMOUNT_INR_PA = Pattern.compile(
            "(?:ctc|package|salary|compensation)[^\\n|]{0,20}?(?:rs\\.?|inr|₹)\\s*(\\d{1,2},\\d{2},\\d{3}|\\d{6,7})(?:\\s*(?:/-)?\\s*(?:per\\s*annum|p\\.?a\\.?|annually|ctc))?"
                    + "|(?:rs\\.?|inr|₹)\\s*(\\d{1,2},\\d{2},\\d{3}|\\d{6,7})\\s*(?:/-)?\\s*(?:per\\s*annum|p\\.a\\.|ctc)", F);

    static double[] salaryRange(String text) {
        Matcher m = AMOUNT_LPA.matcher(text);
        double min = Double.MAX_VALUE, max = -1;
        Matcher r = AMOUNT_INR_PA.matcher(text);
        while (r.find()) {
            String num = r.group(1) != null ? r.group(1) : r.group(2);
            double v = Double.parseDouble(num.replace(",", "")) / 100000.0;
            String before = text.substring(Math.max(0, r.start() - 30), r.start()).toLowerCase(Locale.ROOT);
            if (before.matches("(?s).*(stipend|bond|scholarship|prize|income).*") || v < 1 || v > 100) continue;
            v = Math.round(v * 100) / 100.0;
            min = Math.min(min, v);
            max = Math.max(max, v);
        }
        while (m.find()) {
            String before = text.substring(Math.max(0, m.start() - 60), m.start()).toLowerCase(Locale.ROOT);
            String after = text.substring(m.end(), Math.min(text.length(), m.end() + 25)).toLowerCase(Locale.ROOT);
            String near = before.substring(Math.max(0, before.length() - 30));
            if (near.matches("(?s).*(\\bppo\\b|stipend|scholarship|prize|income|bond|worth|fine|amount).*") || after.matches("(?s)\\s*(per\\s*month|/\\s*month|p\\.?m\\.?\\b|monthly|or less).*")) continue;
            if (before.matches("(?s).*\\bppo\\b[^.\\n|]*$")) continue;
            double a, b;
            if (m.group(3) != null) { a = b = Double.parseDouble(m.group(3)); }
            else { a = Double.parseDouble(m.group(1)); b = Double.parseDouble(m.group(2)); }
            if (a <= 0 || b > 100) continue;
            min = Math.min(min, Math.min(a, b));
            max = Math.max(max, Math.max(a, b));
        }
        return max < 0 ? null : new double[]{min, max};
    }

    static Integer stipend(String text) {
        Matcher m = Pattern.compile("stipend[^\\n|]{0,40}?(?:rs\\.?|inr|₹)\\s*([\\d,]+(?:\\.\\d+)?)\\s*(k\\b|lakhs?|lacs?)?"
                + "|stipend[ \\t]*(?:of|:|-)?[ \\t]*([\\d,]{3,}|\\d+\\s*k\\b)\\s*(lakhs?)?", F).matcher(text);
        if (!m.find()) {
            Matcher pm = Pattern.compile("(?:rs\\.?|inr|₹)\\s*([\\d,]+)\\s*(k\\b)?\\s*(?:per\\s*month|/\\s*month|p\\.m\\.?|pm\\b)", F).matcher(text);
            if (!pm.find()) return null;
            return amount(pm.group(1), pm.group(2));
        }
        if (m.group(1) != null) return amount(m.group(1), m.group(2));
        return amount(m.group(3).replaceAll("\\s*k", ""), m.group(3).toLowerCase(Locale.ROOT).contains("k") ? "k" : m.group(4));
    }

    private static Integer amount(String num, String unit) {
        try {
            double v = Double.parseDouble(num.replace(",", ""));
            if (unit != null) {
                String u = unit.toLowerCase(Locale.ROOT);
                if (u.startsWith("k")) v *= 1000;
                else if (u.startsWith("la")) v *= 100000;
            }
            return v > 0 && v < 1_000_000 ? (int) Math.round(v) : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static Double ppo(String text) {
        Matcher m = Pattern.compile("(?:\\bppo\\b|pre[- ]placement offer)[^\\n|]{0,60}?(?:rs\\.?|₹|inr)?\\s*(\\d+(?:\\.\\d+)?)\\s*(?:lpa|lakhs?)?\\s*(?:(?:-|–|to)\\s*(?:rs\\.?|₹)?\\s*(\\d+(?:\\.\\d+)?))?\\s*(?:lpa|lakhs?)", F).matcher(text);
        if (!m.find()) return null;
        return Double.valueOf(m.group(2) != null ? m.group(2) : m.group(1));
    }

    static void links(String body, ExtractedNotice n) {
        Matcher m = Pattern.compile("(https?://[^\\s)>\\]]+|(?<![\\w/])(?:meet\\.google\\.com|forms\\.gle)/[^\\s)>\\]]+)", F).matcher(body);
        while (m.find()) {
            String url = m.group(1).replaceAll("[.,]+$", "");
            if (!url.startsWith("http")) url = "https://" + url;
            String before = body.substring(Math.max(0, m.start() - 70), m.start()).toLowerCase(Locale.ROOT);
            String lastLine = before.contains("\n\n") ? before.substring(before.lastIndexOf("\n\n")) : before;
            if (url.contains("chat.whatsapp.com") || url.contains("linkedin.com")) { n.otherLinks.add(url); continue; }
            if (lastLine.contains("company registration") || lastLine.contains("company link") || lastLine.contains("register on company")) {
                if (n.companyRegistrationLink == null) n.companyRegistrationLink = url; else n.otherLinks.add(url);
            } else if (n.applicationLink == null && (lastLine.matches("(?s).*(registration|register|apply|form|link)\\s*:?\\s*$") || url.contains("forms.gle") || url.contains("docs.google.com/forms"))) {
                n.applicationLink = url;
            } else if (lastLine.matches("(?s).*\\b(jd|job description)\\b.*") && n.jobDescription == null) {
                n.otherLinks.add(url);
            } else n.otherLinks.add(url);
        }
    }

    /** Lines that look like person names (optionally numbered, with an email / time slot in the next column). */
    static List<Person> people(String body) {
        List<Person> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Pattern email = Pattern.compile("[\\w.+-]+@[\\w-]+\\.[\\w.]+");
        String section = null;
        for (String raw : body.split("\n")) {
            String line = raw.strip().replaceFirst("^\\d{1,3}\\s*[.)\\-:]?[ \\t]+", "");
            if (line.isEmpty()) continue;
            String[] cells = line.split("\\t+|\\s{3,}");
            String first = cells[0]
                    .replaceFirst("(?i)^(?:mr|ms|mrs|miss|dr)\\.?\\s+", "").trim();
            String lowerLine = line.toLowerCase(Locale.ROOT);
            if (cells.length == 1 && lowerLine.matches(".*\\b(intern|engineer|role|analyst|developer|trainee)\\b.*") && line.split(" ").length <= 6) {
                section = line;
                continue;
            }
            if (!first.matches("[A-Za-z][A-Za-z.'’]*(?:\\s+[A-Za-z][A-Za-z.'’]*){1,5}")) continue;
            if (first.toLowerCase(Locale.ROOT).matches(".*\\b(list|students?|candidates?|name|email|role|time|slot|intern|engineer|please|company|the|for|and|with|from|will|are|is|was|be|to|of|our|your|this|that|we|you|shortlisted|selected|round|test|link|batch|college|registration|branch|regards|note|date|venue|team|interview|thank|wish|congratulations|details|stipend|best|assessment|communication|module|journey|about|card|pan|resume|number|roll|register|immediately|systems?|themes?|robotics|documents?|certificates?|aadhar|aadhaar|photo|marksheets?|instructions?|process|criteria|eligibility|location|salary|package|duration|mode|venue|time|day|session|program|programme|application|form|link|report|reporting|dress|code|carry|bring|innovation|finale|technical|aptitude|hr|online|offline|virtual)\\b.*")) continue;
            if (line.endsWith(":") || (cells.length == 1 && line.endsWith("."))) continue;
            String key = first.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
            if (!seen.add(key)) continue;
            String mail = null;
            Matcher em = email.matcher(line);
            if (em.find()) mail = em.group().toLowerCase(Locale.ROOT);
            String note = cells.length > 1 ? Arrays.stream(cells).skip(1).filter(c -> !email.matcher(c).find() && !c.isBlank()).findFirst().orElse(null) : null;
            if (section != null) note = note == null ? section : section + ", " + note;
            out.add(new Person(titleCase(first), mail, note));
        }
        return out;
    }

    private static String titleCase(String s) {
        StringBuilder b = new StringBuilder();
        for (String w : s.toLowerCase(Locale.ROOT).split("\\s+")) {
            if (b.length() > 0) b.append(' ');
            b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return b.toString();
    }

    private static final DateTimeFormatter W = DateTimeFormatter.ofPattern("d MMM yyyy");

    static void warnings(ExtractedNotice n, String all, LocalDateTime ref) {
        for (LocalDateTime d : new LocalDateTime[]{n.driveDate, n.registrationDeadline, n.testDate, n.interviewDate, n.presentationDate}) {
            if (d != null && (d.isAfter(ref.plusDays(300)) || d.isBefore(ref.minusDays(200)))) {
                n.warnings.add("The date " + d.format(W) + " is far from when the message arrived. Check the original for a typo.");
                break;
            }
        }
        if (n.registrationDeadline != null && n.driveDate != null && n.registrationDeadline.isAfter(n.driveDate))
            n.warnings.add("The registration deadline is after the drive date.");
        if (n.packageMaxLpa != null) n.warnings.add("Salary is given as a range (₹" + fmt(n.packageLpa) + "–" + fmt(n.packageMaxLpa) + " LPA).");
        if (n.bondDetails != null) n.warnings.add("The notice mentions a service bond. It is copied into the requirements.");
        if (n.genderRestriction != null) n.warnings.add("This drive is restricted to " + n.genderRestriction.toLowerCase(Locale.ROOT) + " students.");
        if (Pattern.compile("\\battach(ed|ment)\\b|list of students has been attached|subsheet", F).matcher(all).find())
            n.warnings.add("The original refers to an attached list or file that was not imported.");
        if (n.category.equals("NEW_DRIVE") && n.updateHint)
            n.warnings.add("This looks like a reminder or update. If the drive is already in the system, change the type to Update.");
    }

    private static String fmt(Double d) {
        return d == null ? "" : (d % 1 == 0 ? String.valueOf(d.intValue()) : String.valueOf(d));
    }

    static double confidence(ExtractedNotice n) {
        Map<String, Boolean> key = new LinkedHashMap<>();
        switch (n.category) {
            case "NEW_DRIVE" -> {
                key.put("companyName", n.companyName != null);
                key.put("role", n.role != null && !n.lowConfidenceFields.contains("role"));
                key.put("package", n.packageLpa != null || n.stipendPerMonth != null);
                key.put("departments", !n.departments.isEmpty() || n.otherRequirements != null);
                key.put("passoutYears", !n.passoutYears.isEmpty());
                key.put("registrationDeadline", n.registrationDeadline != null || n.driveDate != null);
                key.put("location", n.location != null);
            }
            case "SHORTLIST", "SELECTION" -> {
                key.put("companyName", n.companyName != null);
                key.put("people", !n.people.isEmpty());
            }
            default -> {
                key.put("headline", n.headline != null && !n.headline.isBlank());
                key.put("passoutYears", !n.passoutYears.isEmpty());
            }
        }
        key.forEach((k, ok) -> { if (!ok && !n.lowConfidenceFields.contains(k)) n.lowConfidenceFields.add(k); });
        return key.values().stream().filter(b -> b).count() / (double) key.size();
    }

    // ------------------------------------------------------------------ generic helpers

    private static String sentence(String v) {
        if (v == null) return null;
        int i = v.indexOf(". ");
        return (i > 0 ? v.substring(0, i) : v).trim();
    }

    static String firstGroup(String text, String... patterns) {
        for (String p : patterns) {
            Matcher m = Pattern.compile(p, F).matcher(text);
            if (m.find()) {
                for (int g = 1; g <= m.groupCount(); g++) {
                    if (m.group(g) != null && !m.group(g).isBlank()) return m.group(g).trim().replaceAll("[\\s.;:*]+$", "");
                }
            }
        }
        return null;
    }

    private static LocalDateTime dateNear(String text, LocalDateTime ref, String prefix) {
        Matcher m = Pattern.compile(prefix + DATE + TIME, F).matcher(text);
        Matcher m2 = Pattern.compile(prefix + TIME_FIRST + DATE, F).matcher(text);
        boolean a = m.find(), b = m2.find();
        if (b && (!a || m2.start() <= m.start())) return toDateTime(m2, ref, 4, 1);
        if (a) return toDateTime(m, ref, 1, 14);
        return null;
    }

    private static LocalDateTime dateBefore(String text, LocalDateTime ref, String suffix) {
        Matcher m = Pattern.compile(DATE + TIME + suffix, F).matcher(text);
        return m.find() ? toDateTime(m, ref, 1, 14) : null;
    }

    /** DATE groups (relative to d0): +0..2 d-mon-y, +3..5 mon-d-y, +6..8 numeric dmy, +9..11 iso, +12 relative. TIME: t0..t0+2. */
    static LocalDateTime toDateTime(Matcher m, LocalDateTime ref, int d0, int t0) {
        LocalDate d;
        try {
            if (m.group(d0 + 1) != null) {
                d = LocalDate.of(year(m.group(d0 + 2), ref), month(m.group(d0 + 1)), Integer.parseInt(m.group(d0)));
            } else if (m.group(d0 + 3) != null) {
                d = LocalDate.of(year(m.group(d0 + 5), ref), month(m.group(d0 + 3)), Integer.parseInt(m.group(d0 + 4)));
            } else if (m.group(d0 + 6) != null) {
                d = LocalDate.of(year(m.group(d0 + 8), ref), Integer.parseInt(m.group(d0 + 7)), Integer.parseInt(m.group(d0 + 6)));
            } else if (m.group(d0 + 9) != null) {
                d = LocalDate.of(Integer.parseInt(m.group(d0 + 9)), Integer.parseInt(m.group(d0 + 10)), Integer.parseInt(m.group(d0 + 11)));
            } else if (m.group(d0 + 12) != null) {
                d = m.group(d0 + 12).equalsIgnoreCase("tomorrow") ? ref.toLocalDate().plusDays(1) : ref.toLocalDate();
            } else return null;
        } catch (Exception e) {
            return null;
        }
        LocalTime t = LocalTime.of(23, 59);
        if (m.group(t0) != null) {
            int h = Integer.parseInt(m.group(t0));
            int min = m.group(t0 + 1) == null ? 0 : Integer.parseInt(m.group(t0 + 1));
            String ap = m.group(t0 + 2) == null ? "" : m.group(t0 + 2).toLowerCase(Locale.ROOT).replace(".", "");
            if (ap.equals("pm") && h < 12) h += 12;
            if (ap.equals("am") && h == 12) h = 0;
            if (h <= 23 && min <= 59 && (!ap.isEmpty() || m.group(t0 + 1) != null)) t = LocalTime.of(h, min);
        }
        return LocalDateTime.of(d, t);
    }

    private static int year(String y, LocalDateTime ref) {
        if (y == null) return ref.getYear();
        int v = Integer.parseInt(y.trim());
        return v < 100 ? 2000 + v : v;
    }

    private static int month(String m) {
        String k = m.substring(0, 3).toUpperCase(Locale.ROOT);
        for (Month mo : Month.values()) if (mo.name().startsWith(k)) return mo.getValue();
        throw new IllegalArgumentException("Bad month " + m);
    }
}
