package com.pccoe.placement.service;

import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.ApplicationRepository;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Builds the "resume book" a placement cell sends to a company: one ZIP with every chosen applicant's resume,
 * named PRN_Name, plus a registrations.csv with their profile and form answers.
 */
@Service
public class ResumeBookService {
    private final ApplicationRepository applications;
    private final OpportunityService opportunities;
    private final DocumentService documents;
    private final AuditService audit;

    public ResumeBookService(ApplicationRepository applications, OpportunityService opportunities, DocumentService documents, AuditService audit) {
        this.applications = applications;
        this.opportunities = opportunities;
        this.documents = documents;
        this.audit = audit;
    }

    public record Book(String fileName, byte[] zip, int resumes) {}

    public Book build(Long opportunityId, Collection<Enums.ApplicationStatus> statuses, Collection<Long> applicationIds) {
        Opportunity o = opportunities.get(opportunityId);
        List<Application> list = applications.findByOpportunityIdOrderByAppliedAtAsc(opportunityId).stream()
                .filter(a -> statuses == null || statuses.isEmpty() || statuses.contains(a.getStatus()))
                .filter(a -> applicationIds == null || applicationIds.isEmpty() || applicationIds.contains(a.getId()))
                .toList();
        String base = safe(o.getCompany().getName() + " " + o.getRole());
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        int count = 0;
        try (ZipOutputStream zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
            Set<String> used = new HashSet<>();
            for (Application a : list) {
                StudentDocument r = a.getResume();
                if (r == null) continue;
                String ext = extension(r);
                String name = safe(a.getStudent().getPrn() + "_" + a.getStudent().getName());
                String path = base + "/resumes/" + name + ext;
                for (int i = 2; !used.add(path); i++) path = base + "/resumes/" + name + "_" + i + ext;
                zip.putNextEntry(new ZipEntry(path));
                zip.write(documents.read(r));
                zip.closeEntry();
                count++;
            }
            zip.putNextEntry(new ZipEntry(base + "/registrations.csv"));
            zip.write(csv(o, list).getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        audit.log("RESUME_BOOK", o.getCompany().getName() + " - " + o.getRole() + ": " + count + " resumes");
        return new Book(base + "-resume-book.zip", bytes.toByteArray(), count);
    }

    static String csv(Opportunity o, List<Application> list) {
        List<RegistrationQuestion> qs = o.getRegistrationQuestions();
        StringBuilder sb = new StringBuilder("﻿");
        List<String> head = new ArrayList<>(List.of("PRN", "Name", "Department", "Course", "College", "Passout year", "CGPA", "Percentage",
                "Active backlogs", "Email", "Mobile", "Status", "Applied on", "Resume file"));
        qs.forEach(q -> head.add(q.label()));
        row(sb, head);
        for (Application a : list) {
            Student s = a.getStudent();
            List<String> r = new ArrayList<>(List.of(str(s.getPrn()), str(s.getName()), str(s.getDepartment()), str(s.getCourse()), str(s.getCollege()),
                    str(s.getPassoutYear()), str(s.getCgpa()), str(s.getPercentage()), str(s.getActiveBacklogs()),
                    str(s.getCollegeEmail() != null ? s.getCollegeEmail() : s.getEmail()), str(s.getMobile()), a.getStatus().name(),
                    a.getAppliedAt() == null ? "" : a.getAppliedAt().toLocalDate().toString(),
                    a.getResume() == null ? "(no resume)" : safe(s.getPrn() + "_" + s.getName()) + extension(a.getResume())));
            qs.forEach(q -> r.add(a.getAnswers().getOrDefault(q.id(), "")));
            row(sb, r);
        }
        return sb.toString();
    }

    private static void row(StringBuilder sb, List<String> cells) {
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) sb.append(',');
            String c = cells.get(i) == null ? "" : cells.get(i);
            // Stop spreadsheet formula injection from student-typed answers.
            if (!c.isEmpty() && "=+-@\t\r".indexOf(c.charAt(0)) >= 0 && !c.matches("-?\\d+(\\.\\d+)?")) c = "'" + c;
            sb.append('"').append(c.replace("\"", "\"\"")).append('"');
        }
        sb.append("\r\n");
    }

    private static String str(Object o) { return o == null ? "" : o.toString(); }

    static String safe(String s) {
        String out = s == null ? "" : s.replaceAll("[^A-Za-z0-9._-]+", "_").replaceAll("_+", "_").replaceAll("^_|_$", "");
        return out.length() > 80 ? out.substring(0, 80) : out;
    }

    private static String extension(StudentDocument d) {
        String n = d.getFileName() == null ? "" : d.getFileName();
        int i = n.lastIndexOf('.');
        if (i >= 0 && n.length() - i <= 6) return n.substring(i).toLowerCase(Locale.ROOT);
        String ct = d.getContentType() == null ? "" : d.getContentType();
        return ct.contains("pdf") ? ".pdf" : ct.contains("word") ? ".docx" : ct.contains("png") ? ".png" : ct.contains("jpeg") ? ".jpg" : "";
    }
}
