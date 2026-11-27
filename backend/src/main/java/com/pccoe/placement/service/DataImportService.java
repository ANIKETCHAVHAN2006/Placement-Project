package com.pccoe.placement.service;

import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.*;
import com.pccoe.placement.security.CollegeScope;
import com.pccoe.placement.security.CurrentUser;
import com.pccoe.placement.util.Branches;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Excel/CSV import of the student list (per batch) and of past placement records, so the placement record,
 * NAAC/NIRF reports and recruiter pages are complete from the first day.
 *
 * The browser reads the spreadsheet and sends its rows; this service matches the columns, checks every row and,
 * on a dry run, changes nothing. A real import is recorded as one {@link DataImport} that can be undone.
 * Past placements never notify anyone. Students whose details come from the ERP keep the ERP's values.
 */
@Service
public class DataImportService {
    public static final int MAX_ROWS = 10_000;

    public record Request(String fileName, List<Map<String, String>> rows, boolean dryRun) {}
    public record Issue(int row, String message) {}

    private final StudentRepository students;
    private final PlacementRepository placements;
    private final CompanyRepository companies;
    private final UserRepository users;
    private final ApplicationRepository applications;
    private final DocumentRepository documents;
    private final DataImportRepository imports;
    private final CollegeScope scope;
    private final CurrentUser current;
    private final AuditService audit;

    public DataImportService(StudentRepository students, PlacementRepository placements, CompanyRepository companies,
                             UserRepository users, ApplicationRepository applications, DocumentRepository documents,
                             DataImportRepository imports, CollegeScope scope, CurrentUser current, AuditService audit) {
        this.students = students;
        this.placements = placements;
        this.companies = companies;
        this.users = users;
        this.applications = applications;
        this.documents = documents;
        this.imports = imports;
        this.scope = scope;
        this.current = current;
        this.audit = audit;
    }

    // ------------------------------------------------------------------ columns

    static final Map<String, List<String>> STUDENT_COLUMNS = new LinkedHashMap<>();
    static final Map<String, List<String>> PLACEMENT_COLUMNS = new LinkedHashMap<>();
    static {
        List<String> prn = List.of("prn", "prnno", "prnnumber", "erpid", "studentid", "rollno", "enrollmentno", "enrolmentno", "registrationno");
        List<String> name = List.of("name", "studentname", "fullname", "nameofthestudent", "candidatename");
        List<String> dept = List.of("branch", "department", "dept", "programme", "program", "discipline");
        List<String> passout = List.of("passoutyear", "passout", "batch", "yearofpassing", "graduationyear", "passingyear", "yop");
        List<String> college = List.of("college", "institute", "institution", "campus");
        STUDENT_COLUMNS.put("prn", prn);
        STUDENT_COLUMNS.put("name", name);
        STUDENT_COLUMNS.put("department", dept);
        STUDENT_COLUMNS.put("passoutYear", passout);
        STUDENT_COLUMNS.put("college", college);
        STUDENT_COLUMNS.put("email", List.of("email", "emailid", "collegeemail", "mailid", "emailaddress"));
        STUDENT_COLUMNS.put("mobile", List.of("mobile", "mobileno", "phone", "phoneno", "contact", "contactno", "mobilenumber"));
        STUDENT_COLUMNS.put("course", List.of("course", "degree"));
        STUDENT_COLUMNS.put("cgpa", List.of("cgpa", "cgpi", "cpi"));
        STUDENT_COLUMNS.put("percentage", List.of("percentage", "percent", "aggregate"));
        STUDENT_COLUMNS.put("activeBacklogs", List.of("activebacklogs", "livebacklogs", "currentbacklogs", "activekt", "livekt"));
        STUDENT_COLUMNS.put("totalBacklogs", List.of("totalbacklogs", "backlogs", "backloghistory", "totalkt"));
        STUDENT_COLUMNS.put("gender", List.of("gender", "sex"));
        STUDENT_COLUMNS.put("status", List.of("status", "placementstatus", "outcome", "careerchoice", "remarks", "remark", "comments"));

        PLACEMENT_COLUMNS.put("prn", prn);
        PLACEMENT_COLUMNS.put("name", name);
        PLACEMENT_COLUMNS.put("department", dept);
        PLACEMENT_COLUMNS.put("passoutYear", passout);
        PLACEMENT_COLUMNS.put("college", college);
        PLACEMENT_COLUMNS.put("company", List.of("company", "companyname", "organisation", "organization", "employer", "recruiter", "nameofemployer"));
        PLACEMENT_COLUMNS.put("role", List.of("role", "designation", "profile", "position", "jobrole", "jobprofile", "post"));
        PLACEMENT_COLUMNS.put("package", List.of("package", "packagelpa", "packageinlpa", "ctc", "ctclpa", "ctcinlpa", "salary", "lpa", "annualpackage"));
        PLACEMENT_COLUMNS.put("stipend", List.of("stipend", "stipendpermonth", "monthlystipend"));
        PLACEMENT_COLUMNS.put("type", List.of("type", "jobtype", "offertype", "category"));
        PLACEMENT_COLUMNS.put("location", List.of("location", "joblocation", "city", "placeofposting"));
        PLACEMENT_COLUMNS.put("offerYear", List.of("offeryear", "placementyear", "yearofplacement", "offerdate", "dateofoffer"));
    }

    static String norm(String header) { return header == null ? "" : header.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", ""); }

    /** Which spreadsheet column feeds which field, plus columns that weren't recognised. */
    static Map<String, Object> mapColumns(Collection<String> headers, Map<String, List<String>> spec) {
        // When several columns could feed one field (e.g. "Status" and "Remarks"), the heading that comes earlier in
        // the field's list of names wins, so a real "Status" column beats a "Remarks" column.
        Map<String, String> mapping = new LinkedHashMap<>();
        Map<String, Integer> rank = new HashMap<>();
        List<String> unknown = new ArrayList<>();
        for (String h : headers) {
            String n = norm(h);
            boolean used = false;
            for (var e : spec.entrySet()) {
                int i = e.getValue().indexOf(n);
                if (i < 0) continue;
                used = true;
                if (!rank.containsKey(e.getKey()) || i < rank.get(e.getKey())) { mapping.put(e.getKey(), h); rank.put(e.getKey(), i); }
                break;
            }
            if (!used && !n.isEmpty() && !n.matches("srno|sno|srnumber|serialno|no")) unknown.add(h);
        }
        Map<String, String> ordered = new LinkedHashMap<>();
        for (String f : spec.keySet()) if (mapping.containsKey(f)) ordered.put(f, mapping.get(f));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("mapping", ordered);
        m.put("unknownColumns", unknown);
        return m;
    }

    private static String val(Map<String, String> row, Map<String, String> mapping, String field) {
        String h = mapping.get(field);
        if (h == null) return null;
        String v = row.get(h);
        if (v == null) return null;
        v = v.replace(' ', ' ').trim();
        return v.isEmpty() || v.equals("-") || v.equalsIgnoreCase("na") || v.equalsIgnoreCase("n/a") ? null : v;
    }

    private static final Pattern YEAR = Pattern.compile("(20\\d{2})");

    /** "2027", "2023-2027", "2023-27", "May 2027" -> 2027 (the last 4-digit year, or 20xx from a short ending). */
    static Integer year(String s) {
        if (s == null) return null;
        Matcher m = YEAR.matcher(s);
        Integer last = null;
        while (m.find()) last = Integer.parseInt(m.group(1));
        Matcher shortEnd = Pattern.compile("20\\d{2}\\s*[-/]\\s*(\\d{2})$").matcher(s.trim());
        if (shortEnd.find()) last = 2000 + Integer.parseInt(shortEnd.group(1));
        return last;
    }

    static Double number(String s) {
        if (s == null) return null;
        String t = s.replaceAll("(?i)lpa|lakhs?|lacs?|inr|rs\\.?|₹|/-|per annum|p\\.a\\.|pa", "").replace(",", "").trim();
        try { return Double.parseDouble(t); } catch (NumberFormatException e) { return Double.NaN; }
    }

    // ------------------------------------------------------------------ students

    @Transactional
    public Map<String, Object> importStudents(Request req) {
        List<Map<String, String>> rows = checkSize(req);
        Map<String, Object> cols = mapColumns(headers(rows), STUDENT_COLUMNS);
        @SuppressWarnings("unchecked") Map<String, String> mp = (Map<String, String>) cols.get("mapping");
        for (String required : List.of("prn")) if (!mp.containsKey(required)) throw bad("No PRN column found. Use the template, or name the column \"PRN\".");
        String limitCollege = scope.college();
        // A free-text Remarks column also tells us "Higher studies" / "Not interested" when Status is blank.
        String remarksHeader = headers(rows).stream().filter(h -> norm(h).matches("remarks?|comments")).findFirst().orElse(null);
        Map<String, Student> byPrn = new HashMap<>();
        for (Student s : students.findAll()) if (s.getPrn() != null) byPrn.put(s.getPrn().toUpperCase(Locale.ROOT), s);

        List<Issue> errors = new ArrayList<>(), warnings = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        List<Student> toSave = new ArrayList<>();
        int created = 0, updated = 0, unchanged = 0;
        Map<Integer, Integer> perBatch = new TreeMap<>();
        for (int i = 0; i < rows.size(); i++) {
            int line = i + 2;
            Map<String, String> r = rows.get(i);
            if (r.values().stream().allMatch(v -> v == null || v.isBlank())) continue;
            String prn = val(r, mp, "prn");
            if (prn == null) { errors.add(new Issue(line, "PRN is missing")); continue; }
            prn = prn.toUpperCase(Locale.ROOT).replaceAll("\\s", "");
            if (!prn.matches("[A-Z0-9/-]{4,20}")) { errors.add(new Issue(line, "PRN \"" + prn + "\" doesn't look right (4–20 letters and digits)")); continue; }
            if (!seen.add(prn)) { errors.add(new Issue(line, "PRN " + prn + " appears twice in the file")); continue; }

            String name = val(r, mp, "name");
            String rawDept = val(r, mp, "department");
            String dept = rawDept == null ? null : Branches.canonical(rawDept).orElse(rawDept);
            if (rawDept != null && Branches.canonical(rawDept).isEmpty()) warnings.add(new Issue(line, "Branch \"" + rawDept + "\" isn't one of the usual names; kept as written"));
            Integer passout = year(val(r, mp, "passoutYear"));
            String college = val(r, mp, "college");
            if (limitCollege != null) {
                if (college != null && !college.equalsIgnoreCase(limitCollege)) { errors.add(new Issue(line, "College " + college + " is not yours (" + limitCollege + ")")); continue; }
                college = limitCollege;
            }
            Double cgpa = number(val(r, mp, "cgpa"));
            if (cgpa != null && (cgpa.isNaN() || cgpa < 0 || cgpa > 10)) { errors.add(new Issue(line, "CGPA must be a number from 0 to 10")); continue; }
            Double pct = number(val(r, mp, "percentage"));
            if (pct != null && (pct.isNaN() || pct < 0 || pct > 100)) { errors.add(new Issue(line, "Percentage must be from 0 to 100")); continue; }
            Integer active = intOrNull(val(r, mp, "activeBacklogs")), total = intOrNull(val(r, mp, "totalBacklogs"));
            if ((val(r, mp, "activeBacklogs") != null && active == null) || (val(r, mp, "totalBacklogs") != null && total == null)) { errors.add(new Issue(line, "Backlogs must be whole numbers")); continue; }
            String email = val(r, mp, "email");
            if (email != null && !email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) { warnings.add(new Issue(line, "Email \"" + email + "\" isn't valid; left out")); email = null; }
            Enums.PlacementStatus status = status(val(r, mp, "status"));
            if (status == null && val(r, mp, "status") == null && remarksHeader != null) status = status(val(r, Map.of("x", remarksHeader), "x"));
            boolean freeText = mp.containsKey("status") && norm(mp.get("status")).matches("remarks?|comments");
            if (val(r, mp, "status") != null && status == null && !freeText) warnings.add(new Issue(line, "Status \"" + val(r, mp, "status") + "\" not understood; use Higher studies or Opted out"));
            int nowYear = LocalDate.now().getYear();
            if (passout != null && (passout < 2000 || passout > nowYear + 6)) { errors.add(new Issue(line, "Pass-out year " + passout + " is out of range")); continue; }

            Student s = byPrn.get(prn);
            if (s == null) {
                List<String> missing = new ArrayList<>();
                if (name == null) missing.add("name");
                if (dept == null) missing.add("branch");
                if (passout == null) missing.add("pass-out year");
                if (!missing.isEmpty()) { errors.add(new Issue(line, "New student " + prn + ": " + String.join(", ", missing) + " missing")); continue; }
                s = new Student();
                s.setPrn(prn);
                s.setName(name);
                s.setDepartment(dept);
                s.setPassoutYear(passout);
                s.setCollege(college != null ? college : "PCCOE");
                s.setCourse(Optional.ofNullable(val(r, mp, "course")).orElse("B.E./B.Tech"));
                s.setEmail(email);
                s.setMobile(val(r, mp, "mobile"));
                s.setCgpa(cgpa);
                s.setPercentage(pct);
                if (active != null) s.setActiveBacklogs(active);
                if (total != null) s.setTotalBacklogs(total);
                s.setGender(val(r, mp, "gender"));
                if (status != null) s.setPlacementStatus(status);
                s.setCurrentYear(Math.max(1, Math.min(4, 4 - (passout - academicEndYear()))));
                created++;
                perBatch.merge(passout, 1, Integer::sum);
                toSave.add(s);
                continue;
            }
            if (!scope.allows(s)) { errors.add(new Issue(line, "PRN " + prn + " belongs to another college")); continue; }
            boolean changed = false;
            if (s.getErpSyncedAt() != null) {
                // Details come from the ERP: only the career choice (and blanks) can be set here.
                if (status != null && status != s.getPlacementStatus() && s.getPlacementStatus() != Enums.PlacementStatus.PLACED) { s.setPlacementStatus(status); changed = true; }
                if (s.getEmail() == null && email != null) { s.setEmail(email); changed = true; }
                if (name != null && !name.equalsIgnoreCase(s.getName()) || cgpa != null && !cgpa.equals(s.getCgpa()))
                    warnings.add(new Issue(line, prn + " signs in through the ERP: name, CGPA and backlogs come from the ERP and were not changed"));
            } else {
                changed |= set(s.getName(), name, s::setName);
                changed |= set(s.getDepartment(), dept, s::setDepartment);
                changed |= set(s.getPassoutYear(), passout, s::setPassoutYear);
                if (limitCollege == null) changed |= set(s.getCollege(), college, s::setCollege);
                changed |= set(s.getEmail(), email, s::setEmail);
                changed |= set(s.getMobile(), val(r, mp, "mobile"), s::setMobile);
                changed |= set(s.getCgpa(), cgpa, s::setCgpa);
                changed |= set(s.getPercentage(), pct, s::setPercentage);
                changed |= set(s.getActiveBacklogs(), active, s::setActiveBacklogs);
                changed |= set(s.getTotalBacklogs(), total, s::setTotalBacklogs);
                changed |= set(s.getGender(), val(r, mp, "gender"), s::setGender);
                if (status != null && status != s.getPlacementStatus() && s.getPlacementStatus() != Enums.PlacementStatus.PLACED) { s.setPlacementStatus(status); changed = true; }
            }
            if (changed) { updated++; toSave.add(s); } else unchanged++;
        }
        DataImport batch = null;
        if (!req.dryRun() && (created + updated) > 0) {
            batch = newBatch("STUDENTS", req.fileName(), created, updated, errors.size());
            for (Student s : toSave) if (s.getId() == null) s.setImportBatchId(batch.getId());
            students.saveAll(toSave);
            audit.log("DATA_IMPORT", "Student list " + req.fileName() + ": " + created + " added, " + updated + " updated (import #" + batch.getId() + ")");
        }
        if (req.dryRun()) rollbackOnly();   // a check must not save the in-memory changes to existing students
        Map<String, Object> out = result(req, rows.size(), created, updated, unchanged, errors, warnings, cols, batch);
        out.put("perBatch", perBatch);
        return out;
    }

    private static void rollbackOnly() {
        org.springframework.transaction.interceptor.TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
    }

    // ------------------------------------------------------------------ placements

    @Transactional
    public Map<String, Object> importPlacements(Request req) {
        List<Map<String, String>> rows = checkSize(req);
        Map<String, Object> cols = mapColumns(headers(rows), PLACEMENT_COLUMNS);
        @SuppressWarnings("unchecked") Map<String, String> mp = (Map<String, String>) cols.get("mapping");
        if (!mp.containsKey("company")) throw bad("No company column found. Use the template, or name the column \"Company\".");
        if (!mp.containsKey("prn") && !mp.containsKey("name")) throw bad("The file needs a PRN or a Name column.");
        String limitCollege = scope.college();
        Map<String, Student> byPrn = new HashMap<>();
        for (Student s : students.findAll()) if (s.getPrn() != null) byPrn.put(s.getPrn().toUpperCase(Locale.ROOT), s);
        Set<String> existing = new HashSet<>();
        for (Placement p : placements.findAll()) existing.add(dupKey(p.getPrn() != null ? p.getPrn() : p.getStudentName(), p.getCompanyName(), p.getRole(), p.getPassoutYear()));
        Map<String, Company> companyByName = new HashMap<>();
        for (Company c : companies.findAll()) companyByName.put(c.getName().toLowerCase(Locale.ROOT), c);

        List<Issue> errors = new ArrayList<>(), warnings = new ArrayList<>();
        List<Placement> toSave = new ArrayList<>();
        Set<String> newCompanies = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        int created = 0, unchanged = 0, notLinked = 0;
        Map<Integer, Integer> perBatch = new TreeMap<>();
        for (int i = 0; i < rows.size(); i++) {
            int line = i + 2;
            Map<String, String> r = rows.get(i);
            if (r.values().stream().allMatch(v -> v == null || v.isBlank())) continue;
            String company = val(r, mp, "company");
            String prn = Optional.ofNullable(val(r, mp, "prn")).map(x -> x.toUpperCase(Locale.ROOT).replaceAll("\\s", "")).orElse(null);
            String name = val(r, mp, "name");
            if (company == null) { errors.add(new Issue(line, "Company is missing")); continue; }
            if (prn == null && name == null) { errors.add(new Issue(line, "PRN or name is needed")); continue; }
            Student s = prn == null ? null : byPrn.get(prn);
            if (prn != null && s == null && name == null) { errors.add(new Issue(line, "No student with PRN " + prn + " and no name given")); continue; }
            if (s != null && !scope.allows(s)) { errors.add(new Issue(line, "PRN " + prn + " belongs to another college")); continue; }

            Integer passout = year(val(r, mp, "passoutYear"));
            if (passout == null && s != null) passout = s.getPassoutYear();
            if (passout == null) { errors.add(new Issue(line, "Pass-out year is missing")); continue; }
            if (passout < 2000 || passout > LocalDate.now().getYear() + 2) { errors.add(new Issue(line, "Pass-out year " + passout + " is out of range")); continue; }

            Double pkg = number(val(r, mp, "package"));
            if (pkg != null && pkg.isNaN()) { errors.add(new Issue(line, "Package \"" + val(r, mp, "package") + "\" isn't a number")); continue; }
            if (pkg != null && pkg >= 1000) pkg = Math.round(pkg / 1000.0) / 100.0;   // written in rupees: 550000 -> 5.5 LPA
            if (pkg != null && (pkg < 0 || pkg > 200)) { errors.add(new Issue(line, "Package " + pkg + " LPA looks wrong")); continue; }
            Double stipend = number(val(r, mp, "stipend"));
            if (stipend != null && (stipend.isNaN() || stipend < 0)) { errors.add(new Issue(line, "Stipend isn't a number")); continue; }
            Enums.JobType type = jobType(val(r, mp, "type"));
            if (val(r, mp, "type") != null && type == null) { warnings.add(new Issue(line, "Type \"" + val(r, mp, "type") + "\" not understood; counted as full-time")); }
            if (type == null) type = Enums.JobType.FULL_TIME;
            if (type == Enums.JobType.FULL_TIME && pkg == null) warnings.add(new Issue(line, "No package: this offer won't count towards average or median package"));

            String rawDept = val(r, mp, "department");
            String dept = s != null ? s.getDepartment() : rawDept == null ? null : Branches.canonical(rawDept).orElse(rawDept);
            if (s == null && dept == null) warnings.add(new Issue(line, "No branch: this offer will only appear in the college total"));
            String college = s != null ? s.getCollege() : val(r, mp, "college");
            if (limitCollege != null) {
                if (college != null && !college.equalsIgnoreCase(limitCollege)) { errors.add(new Issue(line, "College " + college + " is not yours (" + limitCollege + ")")); continue; }
                college = limitCollege;
            }
            String role = Optional.ofNullable(val(r, mp, "role")).orElse("-");
            String studentName = s != null ? s.getName() : name;
            String key = dupKey(s != null ? s.getPrn() : (prn != null ? prn : name), company, role, passout);
            if (!existing.add(key)) { unchanged++; continue; }   // already recorded (or twice in this file)
            if (s == null) notLinked++;

            Company c = companyByName.get(company.toLowerCase(Locale.ROOT));
            if (c == null) {
                newCompanies.add(company);
                c = new Company();
                c.setName(company.trim());
                companyByName.put(company.toLowerCase(Locale.ROOT), c);
            }
            Integer offerYear = year(val(r, mp, "offerYear"));
            Placement p = new Placement();
            p.setStudent(s);
            p.setPrn(s != null ? s.getPrn() : prn != null ? prn : name);
            p.setStudentName(studentName);
            p.setDepartment(dept);
            p.setCollege(college != null ? college : "PCCOE");
            p.setPassoutYear(passout);
            p.setCompanyName(c.getName());
            p.setRole(role);
            p.setJobType(type);
            p.setPackageLpa(pkg);
            p.setStipendPerMonth(stipend == null ? null : stipend.intValue());
            p.setLocation(val(r, mp, "location"));
            p.setPlacementYear(offerYear != null ? offerYear : passout - 1);
            p.setAcademicYear((passout - 1) + "-" + String.format("%02d", passout % 100));
            p.setShowInGallery(false);   // nobody consented to the public wall for old records
            p.setCompany(c);
            toSave.add(p);
            created++;
            perBatch.merge(passout, 1, Integer::sum);
        }
        DataImport batch = null;
        if (!req.dryRun() && created > 0) {
            batch = newBatch("PLACEMENTS", req.fileName(), created, 0, errors.size());
            for (Company c : companyByName.values()) if (c.getId() == null) companies.save(c);
            for (Placement p : toSave) {
                p.setImportBatchId(batch.getId());
                Student s = p.getStudent();
                if (s != null) {
                    if (p.getJobType() == Enums.JobType.FULL_TIME || p.getJobType() == Enums.JobType.APPRENTICESHIP || p.getJobType() == Enums.JobType.INTERNSHIP_PPO) s.setPlacementStatus(Enums.PlacementStatus.PLACED);
                    else if (s.getPlacementStatus() == Enums.PlacementStatus.NOT_PLACED) s.setPlacementStatus(Enums.PlacementStatus.INTERNSHIP);
                    students.save(s);
                }
            }
            placements.saveAll(toSave);
            audit.log("DATA_IMPORT", "Past placements " + req.fileName() + ": " + created + " added, " + newCompanies.size() + " new companies (import #" + batch.getId() + ")");
        }
        if (req.dryRun()) rollbackOnly();
        Map<String, Object> out = result(req, rows.size(), created, 0, unchanged, errors, warnings, cols, batch);
        out.put("newCompanies", newCompanies);
        out.put("notLinked", notLinked);   // saved by name: no student account with that PRN (normal for old batches)
        out.put("perBatch", perBatch);
        return out;
    }

    // ------------------------------------------------------------------ history and undo

    public List<DataImport> history() {
        String c = scope.college();
        return imports.findTop50ByOrderByCreatedAtDesc().stream().filter(d -> c == null || c.equalsIgnoreCase(d.getCollege())).toList();
    }

    /**
     * Removes what an import added: all its placement records, and students it created who have not used the
     * portal yet (no login, application, document or other placement). Updates to existing students stay.
     */
    @Transactional
    public Map<String, Object> undo(Long id) {
        DataImport d = imports.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        String c = scope.college();
        if (c != null && !c.equalsIgnoreCase(d.getCollege())) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if (d.getUndoneAt() != null) throw bad("This import was already undone");
        int removed = 0, kept = 0;
        if (d.getKind().equals("PLACEMENTS")) {
            List<Placement> ps = placements.findByImportBatchId(id);
            Set<Student> touched = new HashSet<>();
            for (Placement p : ps) if (p.getStudent() != null) touched.add(p.getStudent());
            placements.deleteAll(ps);
            placements.flush();
            removed = ps.size();
            for (Student s : touched) {
                List<Placement> rest = placements.findByStudent_IdOrderByCreatedAtDesc(s.getId());
                Enums.PlacementStatus st = rest.stream().anyMatch(p -> p.getJobType() != Enums.JobType.INTERNSHIP) ? Enums.PlacementStatus.PLACED
                        : rest.isEmpty() ? Enums.PlacementStatus.NOT_PLACED : Enums.PlacementStatus.INTERNSHIP;
                if (s.getPlacementStatus() == Enums.PlacementStatus.PLACED || s.getPlacementStatus() == Enums.PlacementStatus.INTERNSHIP) {
                    s.setPlacementStatus(st);
                    students.save(s);
                }
            }
        } else {
            for (Student s : students.findByImportBatchId(id)) {
                boolean used = users.findByStudentId(s.getId()).isPresent() || applications.existsByStudent_Id(s.getId())
                        || documents.existsByStudent_Id(s.getId()) || placements.existsByStudent_Id(s.getId());
                if (used) { s.setImportBatchId(null); students.save(s); kept++; }
                else { students.delete(s); removed++; }
            }
        }
        d.setUndoneAt(LocalDateTime.now());
        d.setUndoneBy(current.username());
        imports.save(d);
        audit.log("DATA_IMPORT_UNDO", "Import #" + id + " (" + d.getFileName() + ") undone: " + removed + " removed, " + kept + " kept because they are in use");
        return Map.of("removed", removed, "kept", kept);
    }

    // ------------------------------------------------------------------ helpers

    private List<Map<String, String>> checkSize(Request req) {
        if (req == null || req.rows() == null || req.rows().isEmpty()) throw bad("The file has no rows");
        if (req.rows().size() > MAX_ROWS) throw bad("At most " + MAX_ROWS + " rows per file. Split the file by batch.");
        return req.rows();
    }

    private static Set<String> headers(List<Map<String, String>> rows) {
        Set<String> h = new LinkedHashSet<>();
        rows.stream().limit(50).forEach(r -> h.addAll(r.keySet()));
        return h;
    }

    private DataImport newBatch(String kind, String file, int created, int updated, int skipped) {
        DataImport d = new DataImport();
        d.setKind(kind);
        d.setFileName(file == null || file.isBlank() ? "upload" : file.length() > 200 ? file.substring(0, 200) : file);
        d.setCollege(scope.college());
        d.setCreatedBy(current.username());
        d.setCreated(created);
        d.setUpdated(updated);
        d.setSkipped(skipped);
        return imports.save(d);
    }

    private static Map<String, Object> result(Request req, int total, int created, int updated, int unchanged, List<Issue> errors,
                                              List<Issue> warnings, Map<String, Object> cols, DataImport batch) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("dryRun", req.dryRun());
        m.put("rows", total);
        m.put("created", created);
        m.put("updated", updated);
        m.put("unchanged", unchanged);
        m.put("errorCount", errors.size());
        m.put("errors", errors.stream().limit(300).toList());
        m.put("warningCount", warnings.size());
        m.put("warnings", warnings.stream().limit(300).toList());
        m.putAll(cols);
        if (batch != null) m.put("importId", batch.getId());
        return m;
    }

    static String dupKey(String who, String company, String role, Integer passout) {
        return (norm(who) + "|" + norm(company) + "|" + norm(role == null ? "-" : role) + "|" + passout);
    }

    private static <T> boolean set(T current, T next, java.util.function.Consumer<T> setter) {
        if (next == null || next.equals(current)) return false;
        setter.accept(next);
        return true;
    }

    private static Integer intOrNull(String s) {
        if (s == null) return null;
        try { return Integer.parseInt(s.replaceAll("\\.0+$", "").trim()); } catch (NumberFormatException e) { return null; }
    }

    static Enums.PlacementStatus status(String s) {
        if (s == null) return null;
        String t = s.toLowerCase(Locale.ROOT);
        if (t.contains("higher") || t.matches(".*\\b(ms|m\\.?tech|m\\.?e|mba|pg|gate|gre|abroad)\\b.*")) return Enums.PlacementStatus.HIGHER_STUDIES;
        if (t.contains("opt") || t.contains("not interested") || t.contains("entrepreneur") || t.contains("business") || t.contains("not seeking")) return Enums.PlacementStatus.OPTED_OUT;
        if (t.contains("not placed") || t.contains("unplaced") || t.equals("seeking")) return Enums.PlacementStatus.NOT_PLACED;
        return null;
    }

    static Enums.JobType jobType(String s) {
        if (s == null) return null;
        String t = s.toLowerCase(Locale.ROOT);
        if (t.contains("ppo")) return Enums.JobType.INTERNSHIP_PPO;
        if (t.contains("intern")) return Enums.JobType.INTERNSHIP;
        if (t.contains("apprentice")) return Enums.JobType.APPRENTICESHIP;
        if (t.contains("full") || t.contains("job") || t.contains("fte") || t.contains("placement") || t.contains("regular") || t.contains("dream")) return Enums.JobType.FULL_TIME;
        return null;
    }

    /** Year in which the current academic year ends (June boundary): Nov 2026 -> 2027. */
    private static int academicEndYear() {
        LocalDate d = LocalDate.now();
        return d.getMonthValue() >= 6 ? d.getYear() + 1 : d.getYear();
    }

    private static ResponseStatusException bad(String m) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
}
