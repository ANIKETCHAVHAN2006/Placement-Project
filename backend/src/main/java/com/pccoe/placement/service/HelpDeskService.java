package com.pccoe.placement.service;

import com.pccoe.placement.i18n.LocalizedText;
import com.pccoe.placement.i18n.Msg;
import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.StudentRepository;
import com.pccoe.placement.repo.TicketMessageRepository;
import com.pccoe.placement.repo.TicketRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.*;

/** Student queries to the placement cell, with the full reply history. Coordinators see their department's tickets. */
@Service
public class HelpDeskService {
    static final Set<String> CATEGORIES = Set.of("DRIVE", "ELIGIBILITY", "DOCUMENTS", "OFFER", "ACCOUNT", "OTHER");
    static final int MAX_OPEN = 5;

    private final TicketRepository tickets;
    private final TicketMessageRepository messages;
    private final StudentRepository students;
    private final NotificationService notifications;
    private final AuditService audit;

    public HelpDeskService(TicketRepository tickets, TicketMessageRepository messages, StudentRepository students, NotificationService notifications, AuditService audit) {
        this.tickets = tickets;
        this.messages = messages;
        this.students = students;
        this.notifications = notifications;
        this.audit = audit;
    }

    public List<Ticket> forStudent(Student s) { return tickets.findByStudentIdOrderByUpdatedAtDesc(s.getId()); }

    public List<Ticket> forStaff(User staff, String status) {
        return tickets.findAllByOrderByUpdatedAtDesc().stream()
                .filter(t -> staff.getRole() != Enums.Role.COORDINATOR || Objects.equals(staff.getDepartment(), t.getDepartment()))
                .filter(t -> status == null || status.isBlank() || status.equals(t.getStatus()) || ("WAITING".equals(status) && t.isWaitingForStaff() && !"CLOSED".equals(t.getStatus())))
                .toList();
    }

    public Map<String, Object> thread(Ticket t) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("ticket", t);
        m.put("messages", messages.findByTicketIdOrderByCreatedAtAsc(t.getId()));
        return m;
    }

    public Ticket ownTicket(Student s, Long id) {
        return tickets.findById(id).filter(t -> t.getStudentId().equals(s.getId())).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public Ticket staffTicket(User staff, Long id) {
        Ticket t = tickets.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (staff.getRole() == Enums.Role.COORDINATOR && !Objects.equals(staff.getDepartment(), t.getDepartment())) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return t;
    }

    @Transactional
    public Map<String, Object> open(Student s, String subject, String category, String body) {
        if (blank(subject) || blank(body)) throw bad("Write a subject and your question");
        if (tickets.countByStudentIdAndStatusNot(s.getId(), "CLOSED") >= MAX_OPEN)
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "You have " + MAX_OPEN + " open queries. Close one that's resolved first.");
        Ticket t = new Ticket();
        t.setStudentId(s.getId());
        t.setStudentName(s.getName());
        t.setStudentPrn(s.getPrn());
        t.setDepartment(s.getDepartment());
        t.setSubject(clip(subject, 200));
        t.setCategory(category != null && CATEGORIES.contains(category) ? category : "OTHER");
        tickets.save(t);
        add(t, false, s.getName(), body);
        return thread(t);
    }

    @Transactional
    public Map<String, Object> studentReply(Student s, Long id, String body) {
        Ticket t = ownTicket(s, id);
        if ("CLOSED".equals(t.getStatus())) { t.setStatus("OPEN"); }
        t.setWaitingForStaff(true);
        add(t, false, s.getName(), body);
        return thread(t);
    }

    @Transactional
    public Map<String, Object> staffReply(User staff, Long id, String body, boolean close) {
        Ticket t = staffTicket(staff, id);
        add(t, true, staff.getDisplayName() == null ? "Placement cell" : staff.getDisplayName(), body);
        t.setStatus(close ? "CLOSED" : "ANSWERED");
        t.setWaitingForStaff(false);
        tickets.save(t);
        students.findById(t.getStudentId()).ifPresent(st -> notifications.notify(st, Enums.NotificationType.HELPDESK,
                LocalizedText.of(Msg.of("helpdesk.reply.title", "subject", t.getSubject()), Msg.of("seg.text", "text", clip(body, 200))), "/help/" + t.getId()));
        audit.logAs(staff.getUsername(), "HELPDESK_REPLY", "#" + id + (close ? " (closed)" : ""));
        return thread(t);
    }

    @Transactional
    public Ticket setStatus(Ticket t, String status) {
        if (!Set.of("OPEN", "ANSWERED", "CLOSED").contains(status)) throw bad("Unknown status");
        t.setStatus(status);
        if ("CLOSED".equals(status)) t.setWaitingForStaff(false);
        t.setUpdatedAt(LocalDateTime.now());
        return tickets.save(t);
    }

    private void add(Ticket t, boolean staff, String author, String body) {
        if (blank(body)) throw bad("Write a message");
        TicketMessage m = new TicketMessage();
        m.setTicketId(t.getId());
        m.setFromStaff(staff);
        m.setAuthorName(author);
        m.setBody(clip(body, 4000));
        messages.save(m);
        t.setUpdatedAt(LocalDateTime.now());
        tickets.save(t);
    }

    private static boolean blank(String s) { return s == null || s.isBlank(); }
    private static String clip(String s, int n) { return s == null ? null : s.trim().length() > n ? s.trim().substring(0, n) : s.trim(); }
    private static ResponseStatusException bad(String m) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
}
