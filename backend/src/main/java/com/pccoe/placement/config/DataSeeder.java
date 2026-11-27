package com.pccoe.placement.config;

import com.pccoe.placement.importing.ImportService;
import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.*;
import com.pccoe.placement.service.PlacementService;
import com.pccoe.placement.service.StorageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;

/**
 * Seeds demo data on first start (empty database). All companies and people are fictional.
 * Disable with app.seed.enabled=false.
 */
@Component
public class DataSeeder implements CommandLineRunner {
    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);
    @org.springframework.beans.factory.annotation.Autowired private com.pccoe.placement.repo.CodingProblemRepository codingProblems;
    @org.springframework.beans.factory.annotation.Autowired private com.pccoe.placement.repo.CodingTestRepository codingTests;
    @org.springframework.beans.factory.annotation.Autowired @org.springframework.context.annotation.Lazy private com.pccoe.placement.service.DrivePlanService drivePlan;
    @org.springframework.beans.factory.annotation.Autowired private com.pccoe.placement.repo.DriveFeedbackRepository feedbackRepo;
    @org.springframework.beans.factory.annotation.Autowired private com.pccoe.placement.repo.HodContactRepository hodContacts;

    private static final String MECH = "Mechanical Engineering", COMP = "Computer Engineering", IT = "Information Technology",
            ENTC = "Electronics & Telecommunication", CIVIL = "Civil Engineering", ELEC = "Electrical Engineering",
            AIDS = "Artificial Intelligence & Data Science", AUTO = "Automobile Engineering", PROD = "Production Engineering";
    private static final Map<String, String> DEPT_CODE = new LinkedHashMap<>();
    static {
        DEPT_CODE.put(COMP, "CE"); DEPT_CODE.put(IT, "IT"); DEPT_CODE.put(ENTC, "ET"); DEPT_CODE.put(MECH, "ME");
        DEPT_CODE.put(CIVIL, "CV"); DEPT_CODE.put(ELEC, "EE"); DEPT_CODE.put(AIDS, "AD"); DEPT_CODE.put(AUTO, "AU"); DEPT_CODE.put(PROD, "PR");
    }
    private static final String[] FIRST = {"Aarav", "Vihaan", "Aditya", "Sai", "Arjun", "Rohan", "Omkar", "Pranav", "Siddharth",
            "Yash", "Atharva", "Shreyas", "Kunal", "Tanmay", "Harsh", "Nikhil", "Saurabh", "Abhishek", "Ananya", "Diya", "Isha",
            "Sakshi", "Pooja", "Sneha", "Shruti", "Neha", "Rutuja", "Vaishnavi", "Prachi", "Tanvi", "Gauri", "Mrunal", "Aditi",
            "Riya", "Komal", "Payal"};
    private static final String[] LAST = {"Kulkarni", "Deshmukh", "Patil", "Joshi", "Pawar", "Shinde", "Jadhav", "More",
            "Chavan", "Gaikwad", "Kale", "Bhosale", "Deshpande", "Wagh", "Salunkhe", "Mane", "Gokhale", "Apte", "Sawant",
            "Thakur", "Nair", "Iyer", "Sharma", "Verma", "Mehta", "Shah", "Rao", "Khan", "Fernandes", "Gupta"};

    private final boolean enabled;
    private final UserRepository users;
    private final StudentRepository students;
    private final CompanyRepository companies;
    private final OpportunityRepository opportunities;
    private final ApplicationRepository applications;
    private final PlacementRepository placements;
    private final DocumentRepository documents;
    private final NotificationRepository notifications;
    private final ImportService imports;
    private final StorageService storage;
    private final PasswordEncoder encoder;
    private final com.pccoe.placement.service.SettingsService settings;
    private final Random rnd = new Random(42);
    @org.springframework.beans.factory.annotation.Autowired
    private OfferRepository offerRepo;
    @org.springframework.beans.factory.annotation.Autowired
    private DebarmentRepository debarmentRepo;
    @org.springframework.beans.factory.annotation.Autowired
    private RecruiterProfileRepository recruiterRepo;
    @org.springframework.beans.factory.annotation.Autowired
    private StudentProfileRepository profileRepo;
    @org.springframework.beans.factory.annotation.Autowired
    private InterviewSlotRepository slotRepo;
    @org.springframework.beans.factory.annotation.Autowired
    private PrepResourceRepository prepResources;
    @org.springframework.beans.factory.annotation.Autowired
    private MockTestRepository mockTests;
    @org.springframework.beans.factory.annotation.Autowired
    private InterviewExperienceRepository experienceRepo;
    @org.springframework.beans.factory.annotation.Autowired
    private TicketRepository ticketRepo;
    @org.springframework.beans.factory.annotation.Autowired
    private TicketMessageRepository ticketMessages;
    @org.springframework.beans.factory.annotation.Autowired
    private RecruiterEnquiryRepository enquiryRepo;
    @org.springframework.beans.factory.annotation.Autowired
    private ReferralRepository referralRepo;
    @org.springframework.beans.factory.annotation.Autowired
    private com.pccoe.placement.service.PolicyService policy;

    public DataSeeder(@Value("${app.seed.enabled}") boolean enabled, UserRepository users, StudentRepository students,
                      CompanyRepository companies, OpportunityRepository opportunities, ApplicationRepository applications,
                      PlacementRepository placements, DocumentRepository documents, NotificationRepository notifications,
                      ImportService imports, StorageService storage, PasswordEncoder encoder,
                      com.pccoe.placement.service.SettingsService settings) {
        this.settings = settings;
        this.enabled = enabled;
        this.users = users;
        this.students = students;
        this.companies = companies;
        this.opportunities = opportunities;
        this.applications = applications;
        this.placements = placements;
        this.documents = documents;
        this.notifications = notifications;
        this.imports = imports;
        this.storage = storage;
        this.encoder = encoder;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (enabled) {
            if (users.findByUsernameIgnoreCase("admin").isEmpty()) seedStaff();
        } else {
            bootstrapAdmin();
        }
        seedCollegeLogo();
        if (!enabled || companies.count() > 0) return;
        log.info("Seeding demo data...");
        Map<String, Company> c = seedCompanies();
        List<Student> all = seedStudents();
        Map<String, Opportunity> o = seedOpportunities(c);
        seedHistory(c, all);
        seedApplications(o, all);
        seedDebarment(all);
        seedRecruiters(o);
        // A college-level placement officer: sees only PCCOE&R students.
        User col = new User();
        col.setUsername("pccoer.admin"); col.setDisplayName("PCCOE&R Placement Officer"); col.setRole(Enums.Role.ADMIN);
        col.setCollege("PCCOE&R"); col.setPasswordHash(encoder.encode("admin123")); col.setActive(true);
        users.save(col);
        seedResumeProfile(all.get(0));
        seedDriveDay(o.get("trident"));
        seedPrepAndHelp(all);
        // About half of placed students agree to appear on the public placed-students page.
        int n = 0;
        for (Student st : students.findAll()) if (st.getPlacementStatus() == Enums.PlacementStatus.PLACED && n++ % 2 == 0) { st.setPublicGalleryConsent(true); students.save(st); }
        RecruiterEnquiry enq = new RecruiterEnquiry();
        enq.setCompanyName("Vertex Mobility"); enq.setContactName("Priya Nair"); enq.setEmail("campus@vertexmobility.example.com");
        enq.setRoles("Graduate Engineer Trainee (Mechanical, Electrical)"); enq.setHires("10-15");
        enq.setMessage("We'd like to visit PCCOE for our 2027 batch hiring in January. Please share the placement brochure and available dates.");
        enq.setCreatedAt(LocalDateTime.now().minusHours(5));
        enquiryRepo.save(enq);
        seedReferrals(all);
        seedImports();
        seedCoding();
        seedPlanning(o.get("trident"));
        seedFeedback();
        seedHodContacts();
        log.info("Demo data ready. Student login: 23ME1001 / student123  |  Admin: admin / admin123  |  Coordinator: coord.mech / coord123  |  Recruiter: hr@cloudpeak.example.com / recruit1234");
    }

    /** Installs the bundled PCCOE logo as the default college logo (used on posters) unless one is already set. */
    private void seedCollegeLogo() {
        if (!settings.get(com.pccoe.placement.service.SettingsService.COLLEGE_LOGO, "").isBlank()) return;
        try (var in = getClass().getResourceAsStream("/seed/pccoe-logo.png")) {
            if (in == null) return;
            settings.set(com.pccoe.placement.service.SettingsService.COLLEGE_LOGO, storage.storeLogoBytes("pccoe-logo.png", in.readAllBytes()));
        } catch (Exception e) {
            log.warn("Could not install default college logo: {}", e.getMessage());
        }
    }

    // ------------------------------------------------------------------ staff
    /**
     * Production (demo data off): never create the well-known demo accounts. Instead, when the database has no
     * administrator yet, create one from APP_BOOTSTRAP_ADMIN_USERNAME / APP_BOOTSTRAP_ADMIN_PASSWORD. The officer
     * must set up an authenticator app at first login, and the variable can be removed from .env afterwards.
     */
    private void bootstrapAdmin() {
        if (users.existsByRole(Enums.Role.ADMIN)) return;
        String username = Optional.ofNullable(System.getenv("APP_BOOTSTRAP_ADMIN_USERNAME")).filter(v -> !v.isBlank()).orElse("placement.officer");
        String password = System.getenv("APP_BOOTSTRAP_ADMIN_PASSWORD");
        if (password == null || password.isBlank()) {
            log.warn("No administrator exists. Set APP_BOOTSTRAP_ADMIN_PASSWORD (12+ characters) and restart to create the first one.");
            return;
        }
        if (password.length() < 12 || password.equalsIgnoreCase("admin123")) {
            log.error("APP_BOOTSTRAP_ADMIN_PASSWORD must be at least 12 characters. First administrator NOT created.");
            return;
        }
        User u = new User();
        u.setUsername(username);
        u.setPasswordHash(encoder.encode(password));
        u.setRole(Enums.Role.ADMIN);
        u.setDisplayName("Training & Placement Officer");
        users.save(u);
        log.info("Created the first administrator '{}'. Sign in, set up the authenticator app, then remove APP_BOOTSTRAP_ADMIN_PASSWORD from .env.", username);
    }

    private void seedStaff() {
        user("admin", "admin123", Enums.Role.ADMIN, "Placement Cell Admin", null);
        user("coord.mech", "coord123", Enums.Role.COORDINATOR, "Prof. Mechanical Coordinator", MECH);
        user("coord.comp", "coord123", Enums.Role.COORDINATOR, "Prof. Computer Coordinator", COMP);
    }

    private void user(String username, String password, Enums.Role role, String name, String dept) {
        User u = new User();
        u.setUsername(username);
        u.setPasswordHash(encoder.encode(password));
        u.setRole(role);
        u.setDisplayName(name);
        u.setDepartment(dept);
        users.save(u);
    }

    // ------------------------------------------------------------------ companies
    private Map<String, Company> seedCompanies() {
        Map<String, Company> m = new LinkedHashMap<>();
        Object[][] data = {
                {"Deccan Design Labs", "Engineering Services", "Mechanical & product design", "Engineering design services for automotive and industrial OEMs: CAD modelling, CAE simulation and product validation.", "Pune, Maharashtra", "500-1000"},
                {"Sahyadri Auto Systems", "Automotive", "Automotive components", "Designs and manufactures braking and suspension components for two- and four-wheeler manufacturers.", "Pune, Maharashtra", "1000-5000"},
                {"CloudPeak Software", "IT Services", "Software services", "Builds cloud-native web and mobile products for banking, retail and healthcare clients.", "Pune, Maharashtra", "5000+"},
                {"DataNest Analytics", "Data & AI", "Analytics & AI", "Analytics consulting and machine-learning products for e-commerce and logistics companies.", "Bengaluru, Karnataka", "200-500"},
                {"GreenLeaf Robotics", "Robotics", "Industrial automation", "Builds collaborative robots and automation cells for small and mid-sized factories.", "Pune, Maharashtra", "50-200"},
                {"Nexora Semiconductors", "Semiconductors", "Chip design", "VLSI design and verification services for automotive and IoT chipsets.", "Hyderabad, Telangana", "1000-5000"},
                {"BluePeak FinTech", "Financial Technology", "Payments", "Payments and lending platform serving merchants across India.", "Mumbai, Maharashtra", "1000-5000"},
                {"Kalyani Infra Projects", "Construction", "Infrastructure", "Executes highway, metro and commercial building projects across western India.", "Mumbai, Maharashtra", "1000-5000"},
                {"Indrayani Precision Forge", "Manufacturing", "Forging & machining", "Precision forged and machined parts for automotive, railway and defence customers.", "Chakan, Pune", "1000-5000"},
                {"VoltGrid Energy", "Power & Energy", "Renewable energy", "Designs and installs solar and grid-scale battery storage systems.", "Nashik, Maharashtra", "200-500"},
                {"Trident Consulting Services", "IT Consulting", "Business & IT consulting", "Business analysis, ERP implementation and digital transformation consulting.", "Pune, Maharashtra", "5000+"},
                {"Orbit Telecom Networks", "Telecommunications", "Network services", "Deploys and maintains 4G/5G and fibre networks for telecom operators.", "Pune, Maharashtra", "1000-5000"},
        };
        for (Object[] d : data) {
            Company co = new Company();
            co.setName((String) d[0]);
            co.setIndustry((String) d[1]);
            co.setSector((String) d[2]);
            co.setWhatTheyDo((String) d[3]);
            co.setDescription(d[0] + " is a " + ((String) d[1]).toLowerCase(Locale.ROOT) + " company. " + d[3]);
            co.setHeadquarters((String) d[4]);
            co.setLocation((String) d[4]);
            co.setCompanySize((String) d[5]);
            co.setWebsite("https://example.com/" + ((String) d[0]).toLowerCase(Locale.ROOT).replaceAll("[^a-z]+", "-"));
            m.put((String) d[0], companies.save(co));
        }
        return m;
    }

    // ------------------------------------------------------------------ students
    private List<Student> seedStudents() {
        List<Student> out = new ArrayList<>();
        // Demo accounts first so their PRNs are predictable.
        out.add(student("23ME1001", "Aarav Kulkarni", MECH, "PCCOE", 2027, 7.8, 0, 0, false, "Male"));
        out.add(student("23CE1001", "Ananya Deshmukh", COMP, "PCCOE", 2027, 8.6, 0, 0, false, "Female"));
        for (String dept : DEPT_CODE.keySet()) {
            for (int passout : new int[]{2026, 2027}) {
                int n = (dept.equals(COMP) || dept.equals(IT) || dept.equals(ENTC) || dept.equals(MECH)) ? 10 : 6;
                for (int i = 0; i < n; i++) {
                    String prn = String.format("%02d%s%04d", (passout - 4) % 100, DEPT_CODE.get(dept), 1002 + i + (passout == 2026 ? 500 : 0));
                    String college = i % 7 == 5 ? "PCCOE&R" : (i % 9 == 7 ? "NMIET" : "PCCOE");
                    double cgpa = Math.round((6.0 + rnd.nextDouble() * 3.6) * 100) / 100.0;
                    int backlogs = rnd.nextInt(10) == 0 ? 1 + rnd.nextInt(2) : 0;
                    int active = backlogs > 0 && rnd.nextBoolean() ? 1 : 0;
                    String first = FIRST[rnd.nextInt(FIRST.length)];
                    out.add(student(prn, first + " " + LAST[rnd.nextInt(LAST.length)], dept, college, passout,
                            cgpa, backlogs, active, rnd.nextInt(8) == 0, Arrays.asList(FIRST).indexOf(first) >= 18 ? "Female" : "Male"));
                }
            }
        }
        // Demo resume so the demo student can register straight away.
        Student demo = out.get(0);
        StudentDocument resume = new StudentDocument();
        resume.setStudent(demo);
        resume.setCategory(Enums.DocumentCategory.RESUME);
        resume.setDocType("Resume");
        resume.setLabel("Mechanical Design Resume");
        resume.setFileName("Aarav_Kulkarni_Mechanical_Design_Resume.pdf");
        resume.setContentType("application/pdf");
        byte[] pdf = demoPdf("Aarav Kulkarni - Mechanical Design Resume");
        resume.setSizeBytes((long) pdf.length);
        resume.setStorageKey(storage.storePrivateBytes(pdf));
        resume.setDefaultResume(true);
        resume.setVerificationStatus(Enums.VerificationStatus.VERIFIED);
        documents.save(resume);
        StudentDocument marks = new StudentDocument();
        marks.setStudent(demo);
        marks.setCategory(Enums.DocumentCategory.ACADEMIC);
        marks.setDocType("Semester Marksheet");
        marks.setLabel("SE Semester 4 Marksheet");
        marks.setFileName("SE_Sem4_Marksheet.pdf");
        marks.setContentType("application/pdf");
        byte[] mpdf = demoPdf("Semester 4 Marksheet (demo)");
        marks.setSizeBytes((long) mpdf.length);
        marks.setStorageKey(storage.storePrivateBytes(mpdf));
        documents.save(marks);
        return out;
    }

    private Student student(String prn, String name, String dept, String college, int passout, double cgpa,
                            int backlogs, int active, boolean diploma, String gender) {
        Student s = new Student();
        s.setPrn(prn);
        s.setName(name);
        s.setEmail(name.toLowerCase(Locale.ROOT).replace(' ', '.') + "." + prn.toLowerCase(Locale.ROOT) + "@student.example.edu");
        s.setMobile("98" + String.format("%08d", Math.abs(prn.hashCode()) % 100000000));
        s.setCollege(college);
        s.setDepartment(dept);
        s.setCourse("B.E./B.Tech");
        s.setPassoutYear(passout);
        s.setCurrentYear(Math.max(1, Math.min(4, 4 - (passout - 2027))));
        s.setBatch((passout - 4) + "-" + passout);
        s.setCgpa(cgpa);
        s.setPercentage(Math.round((cgpa * 9.5 + 2) * 10) / 10.0);
        s.setTotalBacklogs(backlogs);
        s.setActiveBacklogs(active);
        s.setDiplomaHolder(diploma);
        s.setGender(gender);
        s.setErpSyncedAt(LocalDateTime.now());
        // Demo students are pre-verified, except 23CE1001 which shows the college-email verification step.
        if (!prn.equals("23CE1001")) {
            s.setCollegeEmail(name.toLowerCase(Locale.ROOT).replaceAll("[^a-z ]", "").replace(' ', '.') + "." + prn.toLowerCase(Locale.ROOT) + "@students.example.edu"); // fictional demo address, never a real mailbox
            s.setEmailVerifiedAt(LocalDateTime.now());
        }
        return students.save(s);
    }

    // ------------------------------------------------------------------ opportunities
    private Map<String, Opportunity> seedOpportunities(Map<String, Company> c) {
        LocalDateTime now = LocalDateTime.now();
        Map<String, Opportunity> m = new LinkedHashMap<>();

        Opportunity o = opp(c.get("Deccan Design Labs"), "Mechanical Design Engineer", Enums.JobType.FULL_TIME, 5.5, null, "Pune",
                String.join(",", MECH, AUTO, PROD), "2027", 7.0, now.plusDays(10), Enums.OpportunityStatus.PUBLISHED);
        o.setDescription("Create 3D models and drawings in CATIA/SolidWorks, run basic FEA, and support prototype validation for automotive interiors.");
        o.setEligibleColleges("PCCOE,PCCOE&R,NMIET");
        o.setVacancies(8);
        o.setPresentationDate(at(now.plusDays(11), 10, 0));
        o.setAptitudeTestDate(at(now.plusDays(13), 10, 0));
        o.setTechnicalInterviewDate(at(now.plusDays(16), 9, 30));
        o.setHrInterviewDate(at(now.plusDays(17), 14, 0));
        o.setResultDate(at(now.plusDays(19), 18, 0));
        o.setJoiningDate(LocalDate.of(2027, 7, 1).atStartOfDay());
        m.put("design", opportunities.save(o));

        o = opp(c.get("Sahyadri Auto Systems"), "Graduate Engineer Trainee", Enums.JobType.FULL_TIME, 4.8, null, "Pune",
                String.join(",", MECH, AUTO, PROD, ELEC), "2027", 6.5, now.plusHours(30), Enums.OpportunityStatus.PUBLISHED);
        o.setDescription("Rotational programme across production, quality and new product development.");
        o.setVacancies(15);
        o.setAptitudeTestDate(at(now.plusDays(4), 9, 0));
        o.setTechnicalInterviewDate(at(now.plusDays(5), 10, 0));
        m.put("gat", opportunities.save(o));

        o = opp(c.get("CloudPeak Software"), "Associate Software Engineer", Enums.JobType.FULL_TIME, 7.5, null, "Pune",
                String.join(",", COMP, IT, AIDS, ENTC), "2027", 7.0, now.plusDays(6), Enums.OpportunityStatus.PUBLISHED);
        o.setDescription("Full-stack development with Java/Spring Boot and React on client projects.");
        o.setVacancies(25);
        o.setWorkMode(Enums.WorkMode.HYBRID);
        o.setAptitudeTestDate(at(now.plusDays(8), 10, 0));
        o.setTechnicalInterviewDate(at(now.plusDays(10), 10, 0));
        o.setHrInterviewDate(at(now.plusDays(10), 15, 0));
        o.setRegistrationQuestions(new ArrayList<>(List.of(
                new RegistrationQuestion("relocate", "Are you willing to relocate anywhere in India?", "YES_NO", null, true, null),
                new RegistrationQuestion("location", "Preferred job location", "CHOICE", List.of("Pune", "Bengaluru", "Hyderabad", "Any"), true, null),
                new RegistrationQuestion("github", "GitHub / portfolio link", "LINK", null, false, "Optional, but it helps the technical panel."))));
        m.put("cloudpeak", opportunities.save(o));

        o = opp(c.get("DataNest Analytics"), "Data Analyst Intern", Enums.JobType.INTERNSHIP_PPO, null, 25000, "Bengaluru",
                String.join(",", COMP, IT, AIDS), "2027", 7.5, now.plusDays(12), Enums.OpportunityStatus.PUBLISHED);
        o.setDescription("Work on SQL, Python and dashboarding for logistics clients. Strong performers receive a pre-placement offer.");
        o.setDuration("6 months");
        o.setDurationMonths(6);
        o.setPpoAvailable(true);
        o.setWorkMode(Enums.WorkMode.HYBRID);
        o.setVacancies(6);
        o.setTechnicalTestDate(at(now.plusDays(14), 11, 0));
        m.put("datanest", opportunities.save(o));

        o = opp(c.get("GreenLeaf Robotics"), "Robotics Intern", Enums.JobType.INTERNSHIP, null, 15000, "Pune",
                String.join(",", MECH, ENTC, ELEC, COMP), "2027,2028", null, now.plusDays(20), Enums.OpportunityStatus.PUBLISHED);
        o.setInternshipSeason(Enums.InternshipSeason.SUMMER);
        o.setDescription("Assemble and program robot cells: ROS, PLC basics and sensor integration.");
        o.setDuration("2 months");
        o.setDurationMonths(2);
        o.setVacancies(4);
        o.setTechnicalInterviewDate(at(now.plusDays(23), 11, 0));
        m.put("robotics", opportunities.save(o));

        o = opp(c.get("Nexora Semiconductors"), "VLSI Design Engineer", Enums.JobType.FULL_TIME, 9.0, null, "Hyderabad",
                String.join(",", ENTC, ELEC), "2027", 7.5, now.plusDays(4), Enums.OpportunityStatus.PUBLISHED);
        o.setDescription("RTL design and verification using Verilog/SystemVerilog.");
        o.setVacancies(5);
        o.setTechnicalTestDate(at(now.plusDays(6), 10, 0));
        m.put("nexora", opportunities.save(o));

        o = opp(c.get("BluePeak FinTech"), "Software Development Engineer", Enums.JobType.FULL_TIME, 12.0, null, "Mumbai",
                String.join(",", COMP, IT, AIDS), "2027", 8.0, now.plusDays(8), Enums.OpportunityStatus.PUBLISHED);
        o.setDescription("Backend engineering for payments infrastructure (Java, Kafka, PostgreSQL).");
        o.setMaxBacklogs(0);
        o.setVacancies(4);
        o.setAptitudeTestDate(at(now.plusDays(9), 10, 0));
        m.put("bluepeak", opportunities.save(o));

        o = opp(c.get("Kalyani Infra Projects"), "Site Engineer", Enums.JobType.FULL_TIME, 4.2, null, "Mumbai",
                CIVIL, "2027", 6.0, now.plusDays(9), Enums.OpportunityStatus.PUBLISHED);
        o.setDescription("Site execution, quantity surveying and quality checks on metro projects.");
        o.setVacancies(10);
        m.put("kalyani", opportunities.save(o));

        o = opp(c.get("Indrayani Precision Forge"), "Production Engineer Trainee", Enums.JobType.FULL_TIME, 4.5, null, "Chakan, Pune",
                String.join(",", MECH, PROD, AUTO), "2027", 6.5, now.minusDays(20), Enums.OpportunityStatus.CLOSED);
        o.setNoticeDate(now.minusDays(28));
        o.setDescription("Shop-floor production planning, process improvement and quality.");
        o.setVacancies(12);
        o.setAptitudeTestDate(at(now.minusDays(16), 10, 0));
        o.setTechnicalInterviewDate(at(now.minusDays(14), 10, 0));
        o.setHrInterviewDate(at(now.minusDays(14), 15, 0));
        o.setResultDate(at(now.minusDays(12), 18, 0));
        o.setJoiningDate(LocalDate.of(2027, 7, 15).atStartOfDay());
        m.put("indrayani", opportunities.save(o));

        o = opp(c.get("Trident Consulting Services"), "Business Analyst", Enums.JobType.FULL_TIME, 6.0, null, "Pune",
                null, "2027", 6.0, now.minusHours(20), Enums.OpportunityStatus.PUBLISHED);
        o.setNoticeDate(now.minusDays(9));
        o.setDescription("Requirement gathering, process mapping and ERP implementation support. Open to all branches.");
        o.setVacancies(20);
        o.setAptitudeTestDate(at(now.plusDays(2), 10, 0));
        o.setGroupDiscussionDate(at(now.plusDays(2), 14, 0));
        o.setHrInterviewDate(at(now.plusDays(4), 10, 0));
        m.put("trident", opportunities.save(o));

        o = opp(c.get("VoltGrid Energy"), "Electrical Design Intern", Enums.JobType.INTERNSHIP, null, 0, "Nashik",
                String.join(",", ELEC, MECH), "2028", null, now.plusDays(15), Enums.OpportunityStatus.PUBLISHED);
        o.setInternshipSeason(Enums.InternshipSeason.WINTER);
        o.setDescription("Unpaid winter internship: solar plant layout and single-line diagrams. Certificate provided.");
        o.setDuration("1 month");
        o.setDurationMonths(1);
        m.put("voltgrid", opportunities.save(o));

        o = opp(c.get("Orbit Telecom Networks"), "Network Engineer", Enums.JobType.FULL_TIME, 5.0, null, "Pune",
                String.join(",", ENTC, IT), "2027", 6.5, now.plusDays(14), Enums.OpportunityStatus.DRAFT);
        o.setPublishedAt(null);
        o.setDescription("5G RAN deployment and optimisation (draft - not yet visible to students).");
        m.put("orbit", opportunities.save(o));
        return m;
    }

    private Opportunity opp(Company c, String role, Enums.JobType type, Double pkg, Integer stipend, String location,
                            String depts, String years, Double minCgpa, LocalDateTime deadline, Enums.OpportunityStatus status) {
        Opportunity o = new Opportunity();
        o.setCompany(c);
        o.setRole(role);
        o.setJobType(type);
        o.setPackageLpa(pkg);
        o.setStipendPerMonth(stipend);
        o.setLocation(location);
        o.setEligibleDepartments(depts);
        o.setEligibleCourses("B.E./B.Tech");
        o.setEligiblePassoutYears(years);
        o.setMinCgpa(minCgpa);
        o.setActiveBacklogsAllowed(false);
        o.setDiplomaAllowed(true);
        o.setRegistrationStart(LocalDateTime.now().minusDays(3));
        o.setRegistrationDeadline(deadline);
        o.setNoticeDate(LocalDateTime.now().minusDays(3));
        o.setStatus(status);
        o.setPublishedAt(status == Enums.OpportunityStatus.DRAFT ? null : LocalDateTime.now().minusDays(3));
        o.setContactPerson("Training & Placement Office");
        o.setContactEmail("tpo@college.example.edu");
        o.setInstructions("Carry college ID card and two printed copies of your resume on the test day.");
        o.setAcademicYear(PlacementService.academicYear(LocalDate.now()));
        o.setSource(Enums.OpportunitySource.MANUAL);
        return o;
    }

    private static LocalDateTime at(LocalDateTime d, int h, int min) {
        return LocalDateTime.of(d.toLocalDate(), LocalTime.of(h, min));
    }

    // ------------------------------------------------------------------ placement history
    private void seedHistory(Map<String, Company> c, List<Student> all) {
        List<Company> list = new ArrayList<>(c.values());
        Map<String, List<String>> deptCompanies = Map.of(
                MECH, List.of("Deccan Design Labs", "Sahyadri Auto Systems", "Indrayani Precision Forge", "GreenLeaf Robotics", "Trident Consulting Services"),
                AUTO, List.of("Sahyadri Auto Systems", "Deccan Design Labs", "Indrayani Precision Forge"),
                PROD, List.of("Indrayani Precision Forge", "Sahyadri Auto Systems"),
                CIVIL, List.of("Kalyani Infra Projects", "Trident Consulting Services"),
                ELEC, List.of("VoltGrid Energy", "Nexora Semiconductors", "Sahyadri Auto Systems"),
                ENTC, List.of("Nexora Semiconductors", "Orbit Telecom Networks", "CloudPeak Software"),
                COMP, List.of("CloudPeak Software", "BluePeak FinTech", "DataNest Analytics", "Trident Consulting Services"),
                IT, List.of("CloudPeak Software", "BluePeak FinTech", "Trident Consulting Services"),
                AIDS, List.of("DataNest Analytics", "CloudPeak Software", "BluePeak FinTech"));
        Map<String, double[]> pkgRange = Map.of(
                "Deccan Design Labs", new double[]{4.5, 6.0}, "Sahyadri Auto Systems", new double[]{4.0, 5.0},
                "Indrayani Precision Forge", new double[]{3.8, 4.6}, "GreenLeaf Robotics", new double[]{5.0, 6.5},
                "Trident Consulting Services", new double[]{5.0, 6.5}, "Kalyani Infra Projects", new double[]{3.6, 4.4},
                "VoltGrid Energy", new double[]{4.2, 5.5}, "Nexora Semiconductors", new double[]{7.5, 10.0},
                "Orbit Telecom Networks", new double[]{4.2, 5.2}, "CloudPeak Software", new double[]{6.0, 8.0});
        Map<String, String> roles = Map.ofEntries(
                Map.entry("Deccan Design Labs", "Design Engineer"), Map.entry("Sahyadri Auto Systems", "Graduate Engineer Trainee"),
                Map.entry("Indrayani Precision Forge", "Production Engineer Trainee"), Map.entry("GreenLeaf Robotics", "Automation Engineer"),
                Map.entry("Trident Consulting Services", "Business Analyst"), Map.entry("Kalyani Infra Projects", "Site Engineer"),
                Map.entry("VoltGrid Energy", "Electrical Design Engineer"), Map.entry("Nexora Semiconductors", "VLSI Design Engineer"),
                Map.entry("Orbit Telecom Networks", "Network Engineer"), Map.entry("CloudPeak Software", "Associate Software Engineer"),
                Map.entry("BluePeak FinTech", "Software Development Engineer"), Map.entry("DataNest Analytics", "Data Analyst"));
        Map<String, String> locations = new HashMap<>();
        list.forEach(co -> locations.put(co.getName(), co.getLocation()));

        // Past batches (2024, 2025 pass-outs) - historical records not linked to current student accounts.
        int[][] years = {{2024, 70}, {2025, 85}};
        for (int[] y : years) {
            for (int i = 0; i < y[1]; i++) {
                String dept = new ArrayList<>(DEPT_CODE.keySet()).get(weightedDept());
                List<String> opts = deptCompanies.get(dept);
                String company = opts.get(rnd.nextInt(opts.size()));
                Placement p = new Placement();
                p.setStudentName(FIRST[rnd.nextInt(FIRST.length)] + " " + LAST[rnd.nextInt(LAST.length)]);
                p.setPrn(String.format("%02d%s%04d", (y[0] - 4) % 100, DEPT_CODE.get(dept), 3000 + i));
                p.setDepartment(dept);
                p.setCollege(i % 7 == 5 ? "PCCOE&R" : "PCCOE");
                p.setPassoutYear(y[0]);
                p.setCompany(c.get(company));
                p.setCompanyName(company);
                p.setRole(roles.get(company));
                p.setJobType(Enums.JobType.FULL_TIME);
                p.setPackageLpa(pkg(pkgRange.get(company), company, y[0] - 2026));
                p.setLocation(locations.get(company));
                p.setPlacementYear(y[0] - 1);
                p.setAcademicYear((y[0] - 1) + "-" + String.format("%02d", y[0] % 100));
                p.setShowInGallery(false);
                p.setCreatedAt(LocalDateTime.of(y[0] - 1, 11, 1, 10, 0).plusDays(i));
                placements.save(p);
            }
        }

        // Final-year 2026 batch: ~60% placed (linked to student accounts).
        for (Student s : all) {
            if (s.getPassoutYear() != 2026) continue;
            if (rnd.nextDouble() > 0.62 || s.getActiveBacklogs() > 0) continue;
            List<String> opts = deptCompanies.get(s.getDepartment());
            String company = opts.get(rnd.nextInt(opts.size()));
            placements.save(linked(s, c.get(company), roles.get(company), Enums.JobType.FULL_TIME,
                    pkg(pkgRange.get(company), company, 0), null, locations.get(company), 2025, "2025-26"));
            s.setPlacementStatus(Enums.PlacementStatus.PLACED);
            students.save(s);
        }
        // 2027 batch internships from last summer (for internship analytics / conversion).
        int k = 0;
        for (Student s : all) {
            if (s.getPassoutYear() != 2027 || !(s.getDepartment().equals(COMP) || s.getDepartment().equals(AIDS) || s.getDepartment().equals(IT))) continue;
            if (k++ % 3 != 0) continue;
            placements.save(linked(s, c.get("DataNest Analytics"), "Data Analyst Intern", Enums.JobType.INTERNSHIP_PPO,
                    null, 20000, "Bengaluru, Karnataka", 2026, "2025-26"));
            if (s.getPlacementStatus() == Enums.PlacementStatus.NOT_PLACED) {
                s.setPlacementStatus(Enums.PlacementStatus.INTERNSHIP);
                students.save(s);
            }
        }
    }

    private Placement linked(Student s, Company c, String role, Enums.JobType type, Double pkg, Integer stipend,
                             String location, int year, String academicYear) {
        Placement p = new Placement();
        p.setStudent(s);
        p.setPrn(s.getPrn());
        p.setStudentName(s.getName());
        p.setDepartment(s.getDepartment());
        p.setCollege(s.getCollege());
        p.setPassoutYear(s.getPassoutYear());
        p.setCompany(c);
        p.setCompanyName(c.getName());
        p.setRole(role);
        p.setJobType(type);
        p.setPackageLpa(pkg);
        p.setStipendPerMonth(stipend);
        p.setLocation(location);
        p.setPlacementYear(year);
        p.setAcademicYear(academicYear);
        LocalDateTime created = LocalDateTime.of(year - 1, 12, 1, 10, 0).plusDays(rnd.nextInt(120));
        p.setCreatedAt(created.isAfter(LocalDateTime.now()) ? LocalDateTime.now().minusDays(rnd.nextInt(30) + 1) : created);
        return p;
    }

    private int weightedDept() {
        int[] w = {20, 16, 14, 16, 6, 7, 10, 5, 6};
        int r = rnd.nextInt(Arrays.stream(w).sum());
        for (int i = 0; i < w.length; i++) { r -= w[i]; if (r < 0) return i; }
        return 0;
    }

    private double pkg(double[] range, String company, int yearOffset) {
        double[] r = range != null ? range : (company.equals("BluePeak FinTech") ? new double[]{10, 14} : new double[]{5.5, 7.5});
        double v = r[0] + rnd.nextDouble() * (r[1] - r[0]) + yearOffset * 0.25;
        return Math.round(v * 10) / 10.0;
    }

    // ------------------------------------------------------------------ applications
    private void seedApplications(Map<String, Opportunity> o, List<Student> all) {
        Student demo = all.get(0);
        StudentDocument resume = documents.findByStudentIdAndCategory(demo.getId(), Enums.DocumentCategory.RESUME).get(0);

        Application selected = app(demo, o.get("indrayani"), resume, Enums.ApplicationStatus.SELECTED, LocalDateTime.now().minusDays(22), true);
        app(demo, o.get("trident"), resume, Enums.ApplicationStatus.TEST, LocalDateTime.now().minusDays(4), null);
        app(demo, o.get("design"), resume, Enums.ApplicationStatus.REGISTERED, LocalDateTime.now().minusDays(1), null);

        // Demo student's offer is waiting for an answer (accepting it creates the placement and poster).
        Offer pending = offer(selected, Enums.OfferStatus.PENDING, LocalDateTime.now().minusDays(1));
        pending.setRespondBy(LocalDate.now().plusDays(2).atTime(23, 59));
        offerRepo.save(pending);

        // Other 2027 students: realistic spread of statuses
        Enums.ApplicationStatus[] closedOutcomes = {Enums.ApplicationStatus.SELECTED, Enums.ApplicationStatus.REJECTED,
                Enums.ApplicationStatus.REJECTED, Enums.ApplicationStatus.HR_INTERVIEW, Enums.ApplicationStatus.WAITLISTED};
        for (Student s : all.subList(1, all.size())) {
            if (s.getPassoutYear() != 2027) continue;
            for (Opportunity op : o.values()) {
                if (op.getStatus() == Enums.OpportunityStatus.DRAFT) continue;
                if (!com.pccoe.placement.util.Lists.allows(op.getEligibleDepartments(), s.getDepartment())) continue;
                if (!com.pccoe.placement.util.Lists.allows(op.getEligiblePassoutYears(), "2027")) continue;
                if (op.getMinCgpa() != null && s.getCgpa() < op.getMinCgpa()) continue;
                if (s.getActiveBacklogs() > 0) continue;
                if (rnd.nextDouble() > 0.55) continue;
                Enums.ApplicationStatus st;
                Boolean appeared = null;
                if (op == o.get("indrayani")) {
                    st = closedOutcomes[rnd.nextInt(closedOutcomes.length)];
                    appeared = true;
                } else if (op == o.get("trident")) {
                    st = rnd.nextBoolean() ? Enums.ApplicationStatus.TEST : Enums.ApplicationStatus.SHORTLISTED;
                } else st = Enums.ApplicationStatus.REGISTERED;
                Application a = app(s, op, seedResume(s), st, LocalDateTime.now().minusDays(1 + rnd.nextInt(5)), appeared);
                if (st == Enums.ApplicationStatus.SELECTED) {
                    offerRepo.save(offer(a, Enums.OfferStatus.ACCEPTED, LocalDateTime.now().minusDays(14)));
                    Placement sp = linked(s, op.getCompany(), op.getRole(), op.getJobType(), op.getPackageLpa(), null,
                            op.getLocation(), LocalDate.now().getYear(), PlacementService.academicYear(LocalDate.now()));
                    sp.setOpportunityId(op.getId());
                    placements.save(sp);
                    s.setPlacementStatus(Enums.PlacementStatus.PLACED);
                    students.save(s);
                }
            }
        }

        // A few offers in different states for the Offers page
        Enums.OfferStatus[] states = {Enums.OfferStatus.ACCEPTED, Enums.OfferStatus.PENDING, Enums.OfferStatus.DECLINED, Enums.OfferStatus.ACCEPTED};
        int i = 0;
        for (String key : List.of("cloudpeak", "bluepeak")) {
            Opportunity op = o.get(key);
            if (op == null) continue;
            for (Application a : applications.findByOpportunityIdOrderByAppliedAtAsc(op.getId())) {
                if (i >= states.length || a.getStudent().getPrn().equals("23CE1001") || a.getStudent().getPlacementStatus() == Enums.PlacementStatus.PLACED) continue;
                if (key.equals("cloudpeak") && i >= 3) break;
                a.setStatus(Enums.ApplicationStatus.SELECTED);
                applications.save(a);
                Enums.OfferStatus st = states[i++];
                Offer f = offer(a, st, LocalDateTime.now().minusDays(st == Enums.OfferStatus.PENDING ? 1 : 6));
                if (st == Enums.OfferStatus.PENDING) f.setRespondBy(LocalDate.now().plusDays(2).atTime(23, 59));
                if (st == Enums.OfferStatus.DECLINED) f.setResponseNote("Preparing for GATE / higher studies");
                offerRepo.save(f);
                if (st == Enums.OfferStatus.ACCEPTED) {
                    Student s = a.getStudent();
                    Placement sp = linked(s, op.getCompany(), op.getRole(), op.getJobType(), op.getPackageLpa(), null,
                            op.getLocation(), LocalDate.now().getYear(), PlacementService.academicYear(LocalDate.now()));
                    sp.setOpportunityId(op.getId());
                    placements.save(sp);
                    s.setPlacementStatus(Enums.PlacementStatus.PLACED);
                    students.save(s);
                }
                if (key.equals("bluepeak")) break;
            }
        }

        note(demo, Enums.NotificationType.OFFER, "Congratulations! Offer from Indrayani Precision Forge",
                "You have been selected for Production Engineer Trainee. Accept or decline the offer in My Offers within 2 days.", "/offers", 1);
        note(demo, Enums.NotificationType.TEST_SCHEDULED, "Trident Consulting Services: test",
                "Business Analyst - aptitude test and group discussion are scheduled. Check the calendar.", "/applications", 2);
        note(demo, Enums.NotificationType.NEW_OPPORTUNITY, "New opportunity: Deccan Design Labs",
                "Mechanical Design Engineer | 5.5 LPA | Pune", "/opportunities/" + o.get("design").getId(), 1);
        note(demo, Enums.NotificationType.DEADLINE, "Sahyadri Auto Systems: Registration closes tomorrow.",
                "Graduate Engineer Trainee - you are eligible and have not registered yet.", "/opportunities/" + o.get("gat").getId(), 0);
    }

    private final Map<Long, StudentDocument> seededResumes = new HashMap<>();

    /** A small generated resume PDF per seeded applicant, so the resume book has files in it. */
    private StudentDocument seedResume(Student s) {
        return seededResumes.computeIfAbsent(s.getId(), k -> {
            StudentDocument d = new StudentDocument();
            d.setStudent(s);
            d.setCategory(Enums.DocumentCategory.RESUME);
            d.setDocType("Resume");
            d.setLabel("Resume");
            d.setFileName(s.getName().replace(' ', '_') + "_Resume.pdf");
            d.setContentType("application/pdf");
            byte[] pdf = demoPdf(s.getName() + " - " + s.getDepartment() + " - Resume (demo)");
            d.setSizeBytes((long) pdf.length);
            d.setStorageKey(storage.storePrivateBytes(pdf));
            d.setDefaultResume(true);
            return documents.save(d);
        });
    }

    /** Two referral posts from 2026 alumni: one live, one waiting for the placement cell. */
    private void seedReferrals(List<Student> all) {
        List<Student> alumni = all.stream().filter(x -> x.getPassoutYear() != null && x.getPassoutYear() == 2026 && x.getPlacementStatus() == Enums.PlacementStatus.PLACED).limit(2).toList();
        if (alumni.size() < 2) return;
        String[][] r = {{"CloudPeak Software", "Associate Software Engineer (off-campus)", "Pune", "My team is hiring 2027 graduates for Java/Spring Boot and React work. Strong SQL and one solid project matter most. I can refer up to 5 people.", "APPROVED"},
                {"Sahyadri Auto Systems", "Design Engineer Trainee", "Chakan, Pune", "Openings in the brake systems design team. SolidWorks/CATIA and GD&T needed.", "PENDING"}};
        for (int i = 0; i < 2; i++) {
            Student a = alumni.get(i);
            Referral ref = new Referral();
            ref.setAlumnusStudentId(a.getId()); ref.setAlumnusName(a.getName()); ref.setAlumnusDepartment(a.getDepartment()); ref.setAlumnusBatch(a.getPassoutYear());
            ref.setAlumnusEmail(a.notificationEmail()); ref.setShowEmail(i == 0);
            ref.setCompanyName(r[i][0]); ref.setRole(r[i][1]); ref.setLocation(r[i][2]); ref.setDescription(r[i][3]); ref.setStatus(r[i][4]);
            ref.setDeadline(LocalDate.now().plusDays(20)); ref.setCreatedAt(LocalDateTime.now().minusDays(2 - i));
            referralRepo.save(ref);
        }
    }

    /** Preparation hub content and one answered help-desk query. All fictional. */
    private void seedPrepAndHelp(List<Student> all) {
        String[][] res = {
                {"Quantitative aptitude: formula sheet", "NOTES", "", "Percentages, ratios, time-speed-distance, work, probability. One page per topic.", "https://www.indiabix.com/aptitude/questions-and-answers/", "2026"},
                {"Trident Consulting: 2025 aptitude pattern", "PAPER", "Trident Consulting Services", "Reconstructed by placed students: 30 aptitude + 20 logical questions in 45 minutes, then group discussion.", "https://www.geeksforgeeks.org/aptitude-questions-and-answers/", "2025"},
                {"CloudPeak Software: Java + DSA interview topics", "NOTES", "CloudPeak Software", "OOP, collections, SQL joins, arrays/strings, one medium DSA problem, a project deep-dive.", "https://leetcode.com/studyplan/top-interview-150/", "2025"},
                {"How to prepare for group discussions", "VIDEO", "", "Structure, entering the discussion, and summarising.", "https://www.youtube.com/results?search_query=group+discussion+tips", "2026"}};
        for (String[] r : res) {
            PrepResource p = new PrepResource();
            p.setTitle(r[0]); p.setKind(r[1]); p.setCompanyName(r[2].isEmpty() ? null : r[2]);
            if (!r[2].isEmpty()) companies.findByNameIgnoreCase(r[2]).ifPresent(c -> p.setCompanyId(c.getId()));
            p.setDescription(r[3]); p.setLink(r[4]); p.setYear(r[5]); p.setCreatedBy("admin");
            prepResources.save(p);
        }
        MockTest t = new MockTest();
        t.setTitle("Aptitude practice test 1");
        t.setInstructions("6 questions, 10 minutes. One mark each, no negative marking.");
        t.setDurationMinutes(10);
        t.setPublished(true);
        String[][] qs = {
                {"A train 150 m long passes a pole in 15 seconds. What is its speed?", "36 km/h", "40 km/h", "45 km/h", "54 km/h", "0", "150/15 = 10 m/s = 36 km/h."},
                {"If 6 workers finish a job in 12 days, how many days will 8 workers take?", "8", "9", "10", "16", "1", "Work = 72 worker-days; 72/8 = 9."},
                {"What is 15% of 15% of 400?", "6", "9", "12", "60", "1", "15% of 400 = 60; 15% of 60 = 9."},
                {"Find the odd one out: 3, 5, 11, 14, 17, 21", "11", "14", "17", "21", "1", "All others are odd."},
                {"A shopkeeper sells an item for ₹540 at a 10% loss. What was the cost price?", "₹486", "₹594", "₹600", "₹640", "2", "CP = 540/0.9 = 600."},
                {"Two dice are thrown. What is the probability that the sum is 7?", "1/12", "1/9", "1/6", "1/3", "2", "6 favourable outcomes out of 36."}};
        List<Map<String, String>> list = new ArrayList<>();
        int i = 1;
        for (String[] q : qs) {
            Map<String, String> m = new LinkedHashMap<>();
            m.put("id", "q" + i++); m.put("text", q[0]); m.put("o0", q[1]); m.put("o1", q[2]); m.put("o2", q[3]); m.put("o3", q[4]); m.put("answer", q[5]); m.put("explanation", q[6]);
            list.add(m);
        }
        t.setQuestions(list);
        mockTests.save(t);

        Student s1 = all.stream().filter(x -> x.getPlacementStatus() == Enums.PlacementStatus.PLACED && x.getPassoutYear() != null && x.getPassoutYear() == 2026).findFirst().orElse(all.get(1));
        experience(s1, "CloudPeak Software", "Associate Software Engineer", "2025", "MEDIUM", "SELECTED", "APPROVED", false,
                "1. Online test (aptitude + 2 coding questions, 75 min)\n2. Technical interview (45 min)\n3. HR (15 min)",
                "The coding round had one array question (two-pointer) and one string question. In the technical round they spent 20 minutes on my final-year project: why I chose Spring Boot, how I handled login, and what I would change. Then SQL: a LEFT JOIN query and the difference between WHERE and HAVING. HR asked about relocation and the bond.",
                "Know your own project end to end. Practise SQL joins. Be honest if you don't know something.");
        experience(all.get(2), "Trident Consulting Services", "Business Analyst", "2025", "EASY", "SELECTED", "APPROVED", true,
                "1. Aptitude + logical (45 min)\n2. Group discussion (20 min)\n3. HR interview",
                "Aptitude was standard: percentages, time and work, seating arrangement. GD topic was 'Is remote work good for freshers?'. Speaking once early with a clear point and summarising at the end worked well. HR was friendly and asked why consulting.",
                "Don't interrupt in the GD. Read about the company's clients before HR.");
        experience(all.get(3), "Nexora Semiconductors", "VLSI Design Engineer", "2025", "HARD", "NOT_SELECTED", "PENDING", false,
                "1. Written test (digital electronics)\n2. Technical interview", "Questions on CMOS inverters, setup and hold time, FSM design and a Verilog snippet to debug. I struggled with timing analysis; revise static timing analysis properly.", "Revise STA and Verilog.");

        Student demo = all.get(0);
        Ticket tk = new Ticket();
        tk.setStudentId(demo.getId()); tk.setStudentName(demo.getName()); tk.setStudentPrn(demo.getPrn()); tk.setDepartment(demo.getDepartment());
        tk.setSubject("Can I register for Sahyadri Auto if I accept the Indrayani offer?"); tk.setCategory("OFFER"); tk.setStatus("ANSWERED"); tk.setWaitingForStaff(false);
        tk.setCreatedAt(LocalDateTime.now().minusDays(1)); tk.setUpdatedAt(LocalDateTime.now().minusHours(20));
        ticketRepo.save(tk);
        msg(tk, false, demo.getName(), "Hi, I have an offer from Indrayani (4.5 LPA). If I accept it, can I still apply for Sahyadri Auto Systems (4.8 LPA)?", LocalDateTime.now().minusDays(1));
        msg(tk, true, "Placement Cell Admin", "Both are Regular-tier jobs, so after you accept Indrayani you can only apply to Dream (8 LPA+) drives. If you want to try for Sahyadri, decide before your offer deadline. You can see this under My Offers → Placement policy.", LocalDateTime.now().minusHours(20));
    }

    private void experience(Student s, String company, String role, String year, String diff, String outcome, String status, boolean anon, String rounds, String text, String tips) {
        InterviewExperience e = new InterviewExperience();
        e.setStudentId(s.getId()); e.setAuthorName(s.getName()); e.setAuthorDepartment(s.getDepartment()); e.setAnonymous(anon);
        e.setCompanyName(company); companies.findByNameIgnoreCase(company).ifPresent(c -> e.setCompanyId(c.getId()));
        e.setRole(role); e.setYear(year); e.setDifficulty(diff); e.setOutcome(outcome); e.setStatus(status);
        e.setRounds(rounds.replace("\\n", "\n")); e.setExperience(text); e.setTips(tips);
        if (status.equals("APPROVED")) { e.setReviewedBy("admin"); e.setReviewedAt(LocalDateTime.now().minusDays(3)); }
        e.setCreatedAt(LocalDateTime.now().minusDays(status.equals("PENDING") ? 1 : 10));
        experienceRepo.save(e);
    }

    private void msg(Ticket t, boolean staff, String author, String body, LocalDateTime at) {
        TicketMessage m = new TicketMessage();
        m.setTicketId(t.getId()); m.setFromStaff(staff); m.setAuthorName(author); m.setBody(body); m.setCreatedAt(at);
        ticketMessages.save(m);
    }

    /** Trident: bookable group-discussion slots for students in the test round, and a live status line. */
    private void seedDriveDay(Opportunity t) {
        if (t == null) return;
        LocalDateTime start = LocalDate.now().plusDays(2).atTime(10, 0);
        for (int i = 0; i < 6; i++) {
            InterviewSlot s = new InterviewSlot();
            s.setOpportunityId(t.getId());
            s.setRound(Enums.ApplicationStatus.TEST);
            s.setStartsAt(start.plusMinutes(45L * i));
            s.setEndsAt(start.plusMinutes(45L * i + 45));
            s.setVenue(i < 3 ? "Seminar Hall A" : "Seminar Hall B");
            s.setCapacity(8);
            slotRepo.save(s);
        }
        t.setLiveStatus("Aptitude test done. Group discussion slots are open: book yours in My Applications.");
        t.setLiveStatusAt(LocalDateTime.now().minusHours(3));
        opportunities.save(t);
    }

    /** A partly filled resume profile for the demo student, with school marks already verified. */
    private void seedResumeProfile(Student s) {
        StudentProfile p = new StudentProfile();
        p.setStudentId(s.getId());
        p.setHeadline("Mechanical engineering student focused on product design and CAD");
        p.setSummary("Final-year Mechanical student who enjoys turning ideas into manufacturable parts. Comfortable with SolidWorks, ANSYS and GD&T, and has led the college BAJA design team.");
        p.setSkills(new ArrayList<>(List.of("SolidWorks", "AutoCAD", "ANSYS", "GD&T", "MATLAB", "Python")));
        p.setProjects(new ArrayList<>(List.of(new LinkedHashMap<>(Map.of("title", "BAJA SAE all-terrain vehicle: suspension design",
                "tech", "SolidWorks, ANSYS, Lotus Shark", "period", "Aug 2025 - Feb 2026",
                "description", "Designed the double-wishbone front suspension; cut unsprung mass by 12% while meeting the 2 g bump load case.")))));
        p.setCertifications(new ArrayList<>(List.of(new LinkedHashMap<>(Map.of("name", "Certified SolidWorks Associate (CSWA)", "issuer", "Dassault Systemes", "year", "2025")))));
        p.setAchievements(new ArrayList<>(List.of("Team captain, PCCOE BAJA team (All-India rank 14, 2026)")));
        p.setLinks(new LinkedHashMap<>(Map.of("linkedin", "https://www.linkedin.com/in/aarav-kulkarni-demo")));
        p.setSchooling(new LinkedHashMap<>(Map.of("tenthPercent", "91.2", "tenthBoard", "Maharashtra State Board", "tenthYear", "2021",
                "twelfthPercent", "84.6", "twelfthBoard", "Maharashtra State Board", "twelfthYear", "2023")));
        p.setVerified(new LinkedHashMap<>(Map.of("schooling", "Verified by admin on " + LocalDate.now().minusDays(5))));
        profileRepo.save(p);
    }

    /** A demo company login (CloudPeak HR) and one sign-up waiting for approval. */
    private void seedRecruiters(Map<String, Opportunity> o) {
        Opportunity cp = o.get("cloudpeak");
        recruiter("hr@cloudpeak.example.com", "Meera Iyer", "Campus Hiring Lead", cp.getCompany(), Enums.RecruiterStatus.APPROVED);
        Company nexora = companies.findByNameIgnoreCase("Nexora Semiconductors").orElse(null);
        recruiter("talent@nexora.example.com", "Rahul Menon", "Talent Acquisition", nexora, Enums.RecruiterStatus.PENDING_APPROVAL);
    }

    private void recruiter(String email, String name, String designation, Company c, Enums.RecruiterStatus status) {
        User u = new User();
        u.setUsername(email);
        u.setEmail(email);
        u.setRole(Enums.Role.RECRUITER);
        u.setDisplayName(name);
        u.setPasswordHash(encoder.encode("recruit1234"));
        u.setActive(status == Enums.RecruiterStatus.APPROVED);
        users.save(u);
        RecruiterProfile p = new RecruiterProfile();
        p.setUserId(u.getId());
        p.setEmail(email);
        p.setContactName(name);
        p.setDesignation(designation);
        p.setPhone("+91 98xxxxxx10");
        p.setCompanyName(c != null ? c.getName() : "Demo Company");
        p.setWebsite("https://" + email.substring(email.indexOf('@') + 1));
        p.setCompanyId(status == Enums.RecruiterStatus.APPROVED && c != null ? c.getId() : null);
        p.setStatus(status);
        p.setEmailVerifiedAt(LocalDateTime.now().minusDays(2));
        p.setCreatedAt(LocalDateTime.now().minusDays(2));
        if (status == Enums.RecruiterStatus.APPROVED) { p.setReviewedBy("admin"); p.setReviewedAt(LocalDateTime.now().minusDays(1)); }
        recruiterRepo.save(p);
    }

    /** One student on the debarment list, so the list and the blocked-eligibility message can be seen. */
    private void seedDebarment(List<Student> all) {
        Student s = all.stream().filter(x -> x.getPrn().startsWith("23CV") && x.getPassoutYear() == 2027).reduce((a, b) -> b).orElse(null);
        if (s == null) return;
        Debarment d = new Debarment();
        d.setStudent(s);
        d.setReason("Registered but did not appear for 2 drives (Kalyani Infra Projects, Trident Consulting Services).");
        d.setAutomatic(true);
        d.setCreatedBy("system");
        d.setCreatedAt(LocalDateTime.now().minusDays(3));
        d.setUntil(LocalDateTime.now().plusDays(27));
        debarmentRepo.save(d);
    }

    private Offer offer(Application a, Enums.OfferStatus status, LocalDateTime issued) {
        Opportunity op = a.getOpportunity();
        Offer f = new Offer();
        f.setStudent(a.getStudent());
        f.setApplicationId(a.getId());
        f.setOpportunityId(op.getId());
        f.setCompanyId(op.getCompany().getId());
        f.setCompanyName(op.getCompany().getName());
        f.setRole(op.getRole());
        f.setJobType(op.getJobType());
        f.setPackageLpa(op.getPackageLpa());
        f.setStipendPerMonth(op.getStipendPerMonth());
        f.setLocation(op.getLocation());
        f.setJoiningDate(op.getJoiningDate());
        f.setTier(policy.tierOf(op));
        f.setStatus(status);
        f.setIssuedAt(issued);
        f.setRespondBy(issued.toLocalDate().plusDays(3).atTime(23, 59));
        if (status != Enums.OfferStatus.PENDING) {
            f.setRespondedAt(issued.plusDays(1));
            f.setRespondedBy("STUDENT");
        }
        return f;
    }

    private Application app(Student s, Opportunity o, StudentDocument resume, Enums.ApplicationStatus st, LocalDateTime at, Boolean appeared) {
        Application a = new Application();
        a.setStudent(s);
        a.setOpportunity(o);
        a.setResume(resume);
        a.setStatus(st);
        a.setAppliedAt(at);
        a.setUpdatedAt(at);
        a.setAppeared(appeared);
        Map<String, String> answers = new LinkedHashMap<>();
        for (RegistrationQuestion q : o.getRegistrationQuestions()) {
            switch (q.type()) {
                case "YES_NO" -> answers.put(q.id(), "Yes");
                case "CHOICE" -> answers.put(q.id(), q.options().get(Math.abs(s.getPrn().hashCode()) % q.options().size()));
                case "LINK" -> answers.put(q.id(), "https://github.com/" + s.getPrn().toLowerCase());
                default -> { }
            }
        }
        a.setAnswers(answers);
        return applications.save(a);
    }

    private void note(Student s, Enums.NotificationType type, String title, String msg, String link, int daysAgo) {
        Notification n = new Notification();
        n.setStudent(s);
        n.setType(type);
        n.setTitle(title);
        n.setMessage(msg);
        n.setLink(link);
        n.setCreatedAt(LocalDateTime.now().minusDays(daysAgo).minusHours(rnd.nextInt(6)));
        notifications.save(n);
    }

    // ------------------------------------------------------------------ imports awaiting review
    private void seedImports() {
        imports.ingest(Enums.ImportSource.EMAIL, "Campus Drive: Shivneri Gears Pvt Ltd - 2027 batch", "hr@shivneri-gears.example.com",
                """
                Dear Placement Officer,

                Company Name: Shivneri Gears Pvt Ltd
                Role: Graduate Engineer Trainee - Gear Design
                CTC: Rs. 5.2 LPA
                Job Location: Ranjangaon, Pune
                Eligible branches: Mechanical, Production and Automobile Engineering (2027 pass-outs) from PCCOE and NMIET
                Eligibility criteria: 6.5 CGPA and above, no active backlogs
                Vacancies: 10
                Last date to register: 20 November 2026, 5 PM
                Aptitude test on 24/11/2026 at 10 AM
                Interviews scheduled on 26th Nov 2026
                Register here: https://forms.example.com/shivneri-2027
                Contact: Ms. R. Joshi, hr@shivneri-gears.example.com
                """, LocalDateTime.now().minusHours(5));
        imports.ingest(Enums.ImportSource.WHATSAPP, null, "+91 98xxxxxx10 (TPO official)",
                "*Internship Alert* 🚀\nPixelForge Studios is hiring UI/UX Design Interns for Computer, IT and AI&DS students of 2028 batch. "
                        + "Stipend 12k per month. Duration: 3 months. Location: Remote. Apply by 25 Nov 2026. Link: https://forms.example.com/pixelforge",
                LocalDateTime.now().minusHours(2));
    }

    private static byte[] demoPdf(String title) {
        String content = "BT /F1 18 Tf 72 720 Td (" + title.replace("(", "").replace(")", "") + ") Tj ET\n"
                + "BT /F1 11 Tf 72 690 Td (Demo document generated by the placement portal seeder.) Tj ET";
        StringBuilder pdf = new StringBuilder("%PDF-1.4\n");
        List<Integer> offsets = new ArrayList<>();
        String[] objs = {
                "<< /Type /Catalog /Pages 2 0 R >>",
                "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >>",
                "<< /Length " + content.length() + " >>\nstream\n" + content + "\nendstream",
                "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>"};
        for (int i = 0; i < objs.length; i++) {
            offsets.add(pdf.length());
            pdf.append(i + 1).append(" 0 obj\n").append(objs[i]).append("\nendobj\n");
        }
        int xref = pdf.length();
        pdf.append("xref\n0 ").append(objs.length + 1).append("\n0000000000 65535 f \n");
        for (int off : offsets) pdf.append(String.format("%010d 00000 n \n", off));
        pdf.append("trailer\n<< /Size ").append(objs.length + 1).append(" /Root 1 0 R >>\nstartxref\n").append(xref).append("\n%%EOF\n");
        return pdf.toString().getBytes(StandardCharsets.ISO_8859_1);
    }

    private static Map<String, String> io(String in, String out) { Map<String, String> m = new LinkedHashMap<>(); m.put("input", in); m.put("output", out); return m; }

    private CodingProblem problem(String title, String diff, String tags, String statement, String inFmt, String outFmt, String cons,
                                  List<Map<String, String>> samples, List<Map<String, String>> hidden, boolean testOnly) {
        CodingProblem p = new CodingProblem();
        p.setTitle(title); p.setDifficulty(diff); p.setTags(tags); p.setStatement(statement); p.setInputFormat(inFmt);
        p.setOutputFormat(outFmt); p.setConstraintsText(cons); p.setSamples(samples); p.setHidden(hidden);
        p.setPublished(true); p.setTestOnly(testOnly); p.setCreatedBy("admin"); p.setUpdatedAt(LocalDateTime.now());
        return codingProblems.save(p);
    }

    /** A few practice problems and one open coding test for 2027 students. */
    private void seedCoding() {
        problem("Sum of two numbers", "EASY", "basics, input-output",
                "Read two integers and print their sum. A warm-up to check how input and output work here.",
                "One line with two integers a and b.", "Print a + b.", "-10^9 <= a, b <= 10^9",
                List.of(io("2 3\n", "5\n")), List.of(io("-7 7\n", "0\n"), io("1000000000 1000000000\n", "2000000000\n"), io("-5 -6\n", "-11\n")), false);
        problem("Reverse words", "EASY", "strings",
                "Given a sentence, print its words in reverse order, separated by single spaces.",
                "One line containing words separated by spaces.", "The words in reverse order.", "1 <= length <= 10^5",
                List.of(io("placements start in july\n", "july in start placements\n")),
                List.of(io("hello\n", "hello\n"), io("a b c d e\n", "e d c b a\n"), io("PCCOE  Pune\n", "Pune PCCOE\n")), false);
        CodingProblem pairs = problem("Pair with given sum", "MEDIUM", "arrays, hashing",
                "Given n integers and a target t, print YES if two different positions hold values that add up to t, otherwise NO.",
                "First line: n and t. Second line: n integers.", "YES or NO.", "2 <= n <= 2*10^5, |values|, |t| <= 10^9",
                List.of(io("5 9\n2 7 11 15 1\n", "YES\n"), io("3 100\n1 2 3\n", "NO\n")),
                List.of(io("2 4\n2 2\n", "YES\n"), io("1 2\n1\n", "NO\n"), io("4 0\n-3 5 3 8\n", "YES\n"), io("4 6\n3 1 1 1\n", "NO\n")), false);
        CodingProblem stairs = problem("Climbing stairs", "MEDIUM", "dynamic programming",
                "You can climb 1 or 2 steps at a time. In how many ways can you reach step n? Print the answer modulo 1000000007.",
                "One integer n.", "The number of ways modulo 1000000007.", "1 <= n <= 10^6",
                List.of(io("3\n", "3\n"), io("5\n", "8\n")),
                List.of(io("1\n", "1\n"), io("10\n", "89\n"), io("100\n", "782204094\n")), true);
        CodingTest t = new CodingTest();
        t.setTitle("Aptitude round practice: coding (2027 batch)");
        t.setInstructions("Two problems, 45 minutes. You can submit as many times as you like; your best submission for each problem counts. The timer keeps running if you close the page.");
        t.setProblemIds(List.of(String.valueOf(pairs.getId()), String.valueOf(stairs.getId())));
        t.setDurationMinutes(45);
        t.setOpensAt(LocalDateTime.now().minusDays(1).withHour(9).withMinute(0).withSecond(0).withNano(0));
        t.setClosesAt(LocalDateTime.now().plusDays(7).withHour(18).withMinute(0).withSecond(0).withNano(0));
        t.setPassoutYear(2027);
        t.setPublished(true);
        t.setCreatedBy("admin");
        codingTests.save(t);
    }

    /** Rooms and labs, and a planned Trident visit: bookings, two interview panels, travel and checklist. */
    private void seedPlanning(Opportunity t) {
        User admin = users.findByUsernameIgnoreCase("admin").orElse(null);
        if (admin == null) return;
        Map<String, Venue> v = new LinkedHashMap<>();
        Object[][] rooms = {
                {"Seminar Hall A", "Main building", "HALL", 180, 0, "Projector, two microphones"},
                {"Seminar Hall B", "Main building", "HALL", 120, 0, "Projector"},
                {"Lab A-201", "A wing", "LAB", 60, 60, "LAN, proctoring cameras"},
                {"Lab A-202", "A wing", "LAB", 60, 58, "2 computers under repair"},
                {"Lab B-105", "B wing", "LAB", 40, 40, null},
                {"Interview cabin 1", "Placement cell", "CABIN", 4, 0, null},
                {"Interview cabin 2", "Placement cell", "CABIN", 4, 0, null},
                {"Interview cabin 3", "Placement cell", "CABIN", 4, 0, null},
                {"GD room", "Placement cell", "ROOM", 15, 0, "Round table for 12"},
                {"Classroom C-301", "C wing", "CLASSROOM", 70, 0, null}};
        for (Object[] r : rooms)
            v.put((String) r[0], drivePlan.saveVenue(null, new com.pccoe.placement.service.DrivePlanService.VenueInput((String) r[0], (String) r[1], (String) r[2],
                    (Integer) r[3], (Integer) r[4], (String) r[5], true, null), admin));
        if (t == null) return;
        LocalDate day = LocalDate.now().plusDays(2);
        java.util.function.BiConsumer<String, Object[]> book = (room, x) -> drivePlan.book(t.getId(), null,
                new com.pccoe.placement.service.DrivePlanService.BookingInput(v.get(room).getId(), (String) x[0], day.atTime((LocalTime) x[1]), day.atTime((LocalTime) x[2]), null), admin);
        book.accept("Seminar Hall A", new Object[]{"Pre-placement talk", LocalTime.of(9, 0), LocalTime.of(10, 0)});
        book.accept("Lab A-201", new Object[]{"Online aptitude test", LocalTime.of(10, 0), LocalTime.of(12, 30)});
        book.accept("Lab A-202", new Object[]{"Online aptitude test", LocalTime.of(10, 0), LocalTime.of(12, 30)});
        book.accept("GD room", new Object[]{"Group discussion", LocalTime.of(13, 30), LocalTime.of(15, 0)});
        book.accept("Interview cabin 1", new Object[]{"Technical interviews (Panel 1)", LocalTime.of(14, 0), LocalTime.of(18, 0)});
        book.accept("Interview cabin 2", new Object[]{"Technical interviews (Panel 2)", LocalTime.of(14, 0), LocalTime.of(18, 0)});
        for (int i = 1; i <= 2; i++)
            drivePlan.savePanel(t.getId(), null, new com.pccoe.placement.service.DrivePlanService.PanelInput("Panel " + i, Enums.ApplicationStatus.TEST,
                    v.get("Interview cabin " + i).getId(), day.atTime(14, 0), i == 1 ? "Neha Joshi (Senior Consultant)\nRahul Mehta (Tech Lead)" : "Kiran Rao (Manager)",
                    i == 1 ? "Prof. S. Patil" : "Prof. A. Kulkarni", i == 1 ? "Omkar, Sakshi" : "Pranav", null), admin);
        drivePlan.assign(t.getId(), Enums.ApplicationStatus.TEST, false, false, admin);
        DriveVisit in = new DriveVisit();
        in.setTeamSize(4);
        in.setTeamMembers("Neha Joshi, Senior Consultant, 98xxxxxx01\nRahul Mehta, Tech Lead\nKiran Rao, Manager\nPriya Shah, HR");
        in.setArrivalAt(day.atTime(8, 30));
        in.setDepartureAt(day.atTime(18, 30));
        in.setTravelMode("CAR");
        in.setTravelDetails("Coming from Hinjewadi office, own car");
        in.setMeals(6);
        in.setDietaryNotes("2 vegetarian, 1 Jain");
        in.setEquipment("Projector with HDMI, 2 extension boards, printer access");
        in.setFacultyHost("Prof. S. Patil");
        in.setHostPhone("9800000000");
        List<Map<String, String>> list = new ArrayList<>();
        int i = 0;
        for (String item : com.pccoe.placement.service.DrivePlanService.DEFAULT_CHECKLIST)
            list.add(new LinkedHashMap<>(Map.of("item", item, "done", String.valueOf(i++ < 2))));
        in.setChecklist(list);
        drivePlan.saveVisit(t.getId(), in, admin);
    }

    /** Feedback from companies whose drives are over: three answered (one quote approved for the website), one waiting. */
    private void seedFeedback() {
        // Last season's drives (2026 batch, now archived) that the feedback belongs to
        List<Opportunity> past = new ArrayList<>();
        String[][] last = {{"Production Engineer Trainee", "Chakan, Pune"}, {"Graduate Engineer Trainee", "Pune"}, {"Software Engineer", "Hinjewadi, Pune"}, {"Design Engineer", "Bhosari, Pune"}};
        List<Company> cs = companies.findAll().stream().filter(x -> !x.getName().startsWith("Indrayani") && !x.getName().startsWith("CloudPeak")).toList();
        for (int i = 0; i < last.length && i < cs.size(); i++) {
            Opportunity x = opp(cs.get(i), last[i][0], Enums.JobType.FULL_TIME, 4.0 + i, null, last[i][1], null, "2026", 6.0,
                    LocalDateTime.now().minusMonths(5 + i), Enums.OpportunityStatus.ARCHIVED);
            x.setDriveDate(LocalDateTime.now().minusMonths(5 + i).plusDays(5).withHour(10).withMinute(0));
            x.setContactEmail("campus@" + cs.get(i).getName().toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "") + ".example.com");
            past.add(opportunities.save(x));
        }
        int[][] r = {{4, 4, 4, 5, 4, 5, 5, 4}, {3, 3, 4, 4, 3, 4, 4, 3}, {5, 4, 4, 5, 5, 5, 4, 5}};
        String[] gaps = {"More hands-on SQL and Git; a few students had not written unit tests before.",
                "Communication in the GD round was weak for many. Basic Excel and reporting skills would help.",
                "Strong fundamentals. Some exposure to cloud basics (AWS/Azure) would make them job-ready sooner."};
        for (int i = 0; i < past.size() && i < 4; i++) {
            Opportunity x = past.get(i);
            DriveFeedback f = new DriveFeedback();
            f.setOpportunityId(x.getId());
            f.setCompanyId(x.getCompany().getId());
            f.setRequestedAt(LocalDateTime.now().minusDays(20 - i));
            f.setRequestedBy("admin");
            f.setSentTo(x.getContactEmail());
            if (i < 3) {
                int[] v = r[i];
                f.setTechnical(v[0]); f.setCommunication(v[1]); f.setAptitude(v[2]); f.setAttitude(v[3]);
                f.setArrangements(v[4]); f.setCoordination(v[5]); f.setHospitality(v[6]); f.setOverall(v[7]);
                f.setWouldReturn(i == 1 ? "MAYBE" : "YES");
                f.setHiresNextYear(new int[]{8, 3, 12}[i]);
                f.setSkillsGap(gaps[i]);
                f.setStrengths(i == 1 ? "Punctual and well-prepared resumes." : "Good problem solving and eagerness to learn.");
                f.setArrangementComments(i == 1 ? "Lab internet dropped for 15 minutes during the test." : "Smooth schedule; rooms were ready on time.");
                f.setRespondentName(i == 0 ? "Neha Joshi" : "HR team");
                f.setRespondentRole(i == 0 ? "Talent Acquisition Lead" : "HR");
                if (i != 1) { f.setQuote(i == 0 ? "Well-organised drive and students with solid fundamentals. We look forward to coming back next year."
                        : "PCCOE students were among the best prepared we met this season."); f.setAllowQuote(true); }
                f.setQuoteApproved(i == 0);
                if (i == 0) f.setQuoteApprovedBy("admin");
                f.setSubmittedAt(LocalDateTime.now().minusDays(15 - i));
                f.setSubmittedVia(i == 2 ? "PORTAL" : "LINK");
            } else {
                f.setExpiresAt(LocalDateTime.now().plusDays(25));
            }
            feedbackRepo.save(f);
        }
    }

    /** Heads of department who get the Monday report (fictional college addresses). */
    private void seedHodContacts() {
        Object[][] h = {{MECH, "Dr. R. Deshpande", "hod.mech@pccoepune.org"}, {COMP, "Dr. S. Kulkarni", "hod.comp@pccoepune.org"}, {IT, "Dr. A. Joshi", "hod.it@pccoepune.org"}};
        for (Object[] x : h) {
            HodContact c = new HodContact();
            c.setDepartment((String) x[0]);
            c.setName((String) x[1]);
            c.setEmail((String) x[2]);
            hodContacts.save(c);
        }
    }
}
