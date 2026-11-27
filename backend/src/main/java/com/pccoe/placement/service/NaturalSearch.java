package com.pccoe.placement.service;

import com.pccoe.placement.model.Enums;
import com.pccoe.placement.model.Opportunity;
import com.pccoe.placement.util.Lists;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lightweight natural-language search, e.g. "mechanical internships in Pune with stipend above 15000".
 * Parses department / type / location / pay constraints; remaining words match company, role or description.
 * (Phase 2 can swap this for an LLM that emits the same Query record.)
 */
public final class NaturalSearch {
    private NaturalSearch() {}

    public record Query(Set<String> departments, Set<Enums.JobType> types, String location,
                        Integer minStipend, Double minPackage, Double maxPackage, List<String> keywords) {}

    private static final Map<String, String> DEPT_WORDS = Map.ofEntries(
            Map.entry("mechanical", "Mechanical Engineering"), Map.entry("mech", "Mechanical Engineering"),
            Map.entry("computer", "Computer Engineering"), Map.entry("comp", "Computer Engineering"), Map.entry("cse", "Computer Engineering"),
            Map.entry("it", "Information Technology"), Map.entry("entc", "Electronics & Telecommunication"),
            Map.entry("e&tc", "Electronics & Telecommunication"), Map.entry("electronics", "Electronics & Telecommunication"),
            Map.entry("civil", "Civil Engineering"), Map.entry("electrical", "Electrical Engineering"),
            Map.entry("aids", "Artificial Intelligence & Data Science"), Map.entry("ai&ds", "Artificial Intelligence & Data Science"),
            Map.entry("automobile", "Automobile Engineering"), Map.entry("production", "Production Engineering"));

    private static final Set<String> STOP = Set.of("show", "me", "find", "all", "the", "a", "an", "for", "in", "at", "with",
            "and", "or", "of", "above", "over", "more", "than", "below", "under", "less", "jobs", "job", "opportunities",
            "opportunity", "roles", "role", "students", "student", "stipend", "package", "salary", "ctc", "lpa", "rs", "inr",
            "per", "month", "internships", "internship", "intern", "full", "time", "full-time", "fulltime", "ppo", "paid",
            "unpaid", "remote", "hybrid", "engineering", "dept", "department", "branch", "located", "based", "near");

    public static Query parse(String q) {
        String s = q == null ? "" : q.toLowerCase(Locale.ROOT).replace("₹", " ").replace(",", "");
        Set<String> depts = new LinkedHashSet<>();
        Set<Enums.JobType> types = new LinkedHashSet<>();
        for (String w : s.split("[^a-z&]+")) if (DEPT_WORDS.containsKey(w)) depts.add(DEPT_WORDS.get(w));
        if (s.contains("ppo")) types.add(Enums.JobType.INTERNSHIP_PPO);
        else if (s.contains("intern")) { types.add(Enums.JobType.INTERNSHIP); types.add(Enums.JobType.INTERNSHIP_PPO); }
        if (s.contains("full time") || s.contains("full-time") || s.contains("fulltime") || s.contains("placement")) types.add(Enums.JobType.FULL_TIME);
        if (s.contains("apprentice")) types.add(Enums.JobType.APPRENTICESHIP);

        String location = null;
        Matcher lm = Pattern.compile("\\b(?:in|at|near|based in|located in)\\s+([a-z][a-z ]{1,25}?)(?=\\s+(?:with|for|above|over|under|below|having|and|paying)\\b|$)").matcher(s);
        while (lm.find()) {
            String cand = lm.group(1).trim();
            if (!DEPT_WORDS.containsKey(cand) && !cand.startsWith("intern")) { location = cand; break; }
        }
        if (s.contains("remote")) location = "remote";

        Integer minStipend = null;
        Double minPkg = null, maxPkg = null;
        Matcher sm = Pattern.compile("stipend\\s*(?:of\\s*)?(?:above|over|more than|>|at least|min(?:imum)?)?\\s*(\\d+)\\s*(k)?").matcher(s);
        if (sm.find()) minStipend = Integer.parseInt(sm.group(1)) * (sm.group(2) != null ? 1000 : 1);
        Matcher pm = Pattern.compile("(above|over|more than|>|at least|below|under|less than|<)\\s*(\\d+(?:\\.\\d+)?)\\s*(?:lpa|lakh)").matcher(s);
        while (pm.find()) {
            double v = Double.parseDouble(pm.group(2));
            if (pm.group(1).matches("below|under|less than|<")) maxPkg = v; else minPkg = v;
        }
        Matcher pm2 = Pattern.compile("(?:package|ctc|salary)\\s*(?:above|over|more than|>|at least)\\s*(\\d+(?:\\.\\d+)?)").matcher(s);
        if (minPkg == null && pm2.find()) minPkg = Double.parseDouble(pm2.group(1));
        if (s.contains("paid") && !s.contains("unpaid") && minStipend == null) minStipend = 1;

        List<String> keywords = new ArrayList<>();
        String locWords = location == null ? "" : location;
        for (String w : s.split("[^a-z0-9&.+#]+")) {
            if (w.isBlank() || STOP.contains(w) || DEPT_WORDS.containsKey(w) || w.matches("\\d+(\\.\\d+)?k?")) continue;
            if (Arrays.asList(locWords.split(" ")).contains(w)) continue;
            keywords.add(w);
        }
        return new Query(depts, types, location, minStipend, minPkg, maxPkg, keywords);
    }

    public static boolean matches(Query q, Opportunity o) {
        if (!q.departments().isEmpty() && !Lists.split(o.getEligibleDepartments()).isEmpty()
                && q.departments().stream().noneMatch(d -> Lists.allows(o.getEligibleDepartments(), d))) return false;
        if (!q.types().isEmpty() && !q.types().contains(o.getJobType())) return false;
        if (q.location() != null) {
            boolean remote = q.location().equals("remote") && o.getWorkMode() == Enums.WorkMode.REMOTE;
            if (!remote && (o.getLocation() == null || !o.getLocation().toLowerCase(Locale.ROOT).contains(q.location()))) return false;
        }
        if (q.minStipend() != null && (o.getStipendPerMonth() == null || o.getStipendPerMonth() < q.minStipend())) return false;
        if (q.minPackage() != null && (o.getPackageLpa() == null || o.getPackageLpa() < q.minPackage())) return false;
        if (q.maxPackage() != null && (o.getPackageLpa() == null || o.getPackageLpa() > q.maxPackage())) return false;
        if (!q.keywords().isEmpty()) {
            String hay = (o.getCompany().getName() + " " + o.getRole() + " " + Objects.toString(o.getDescription(), "") + " "
                    + Objects.toString(o.getCompany().getIndustry(), "") + " " + Objects.toString(o.getLocation(), "")).toLowerCase(Locale.ROOT);
            for (String k : q.keywords()) if (!hay.contains(k)) return false;
        }
        return true;
    }
}
