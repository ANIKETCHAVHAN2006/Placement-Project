package com.pccoe.placement.service;

import com.pccoe.placement.i18n.LocalizedText;
import com.pccoe.placement.i18n.Msg;
import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.OfferRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Offers: issued when a student is marked Selected, answered by the student (or recorded by the placement cell)
 * before a deadline. Only an accepted offer counts as a placement.
 */
@Service
public class OfferService {
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("d MMM, h:mm a");
    private final OfferRepository offers;
    private final PolicyService policy;
    private final PlacementService placements;
    private final NotificationService notifications;
    private final StorageService storage;
    private final AuditService audit;

    public OfferService(OfferRepository offers, PolicyService policy, PlacementService placements,
                        NotificationService notifications, StorageService storage, AuditService audit) {
        this.offers = offers;
        this.policy = policy;
        this.placements = placements;
        this.notifications = notifications;
        this.storage = storage;
        this.audit = audit;
    }

    public Offer get(Long id) {
        return offers.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Offer not found"));
    }

    public Offer own(Student s, Long id) {
        Offer o = get(id);
        if (!o.getStudent().getId().equals(s.getId())) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Offer not found");
        return o;
    }

    public List<Offer> forStudent(Student s) { return offers.findByStudent_IdOrderByIssuedAtDesc(s.getId()); }

    public List<Offer> all(Enums.OfferStatus status) {
        return status == null ? offers.findAllByOrderByIssuedAtDesc() : offers.findAllByOrderByIssuedAtDesc().stream().filter(o -> o.getStatus() == status).toList();
    }

    /** Creates the offer for a selected application (once). */
    @Transactional
    public Offer issue(Application a) {
        Optional<Offer> existing = offers.findFirstByApplicationId(a.getId());
        if (existing.isPresent() && existing.get().getStatus() != Enums.OfferStatus.REVOKED) return existing.get();
        Opportunity op = a.getOpportunity();
        Offer o = existing.orElseGet(Offer::new);
        o.setStudent(a.getStudent());
        o.setApplicationId(a.getId());
        o.setOpportunityId(op.getId());
        o.setCompanyId(op.getCompany().getId());
        o.setCompanyName(op.getCompany().getName());
        o.setRole(op.getRole());
        o.setJobType(op.getJobType());
        o.setPackageLpa(op.getPackageLpa());
        o.setStipendPerMonth(op.getStipendPerMonth());
        o.setLocation(op.getLocation());
        o.setJoiningDate(op.getJoiningDate());
        o.setTier(policy.tierOf(op));
        o.setStatus(Enums.OfferStatus.PENDING);
        o.setIssuedAt(LocalDateTime.now());
        o.setRespondBy(LocalDate.now().plusDays(policy.get().offerResponseDays()).atTime(LocalTime.of(23, 59)));
        o.setRespondedAt(null);
        o.setRespondedBy(null);
        o.setResponseNote(null);
        o.setReminderSent(false);
        offers.save(o);
        notifications.notify(a.getStudent(), Enums.NotificationType.OFFER,
                LocalizedText.of(Msg.of("offer.issued.title", "company", o.getCompanyName()),
                        Msg.of("offer.issued.body", "role", o.getRole(), "respondBy", o.getRespondBy().truncatedTo(java.time.temporal.ChronoUnit.MINUTES).toString())), "/offers");
        audit.log("OFFER_ISSUED", o.getCompanyName() + " - " + o.getRole() + " to " + a.getStudent().getPrn());
        return o;
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public Offer accept(Student s, Long id) {
        Offer o = own(s, id);
        requirePending(o, true);
        return doAccept(o, "STUDENT", null);
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public Offer decline(Student s, Long id, String reason) {
        Offer o = own(s, id);
        requirePending(o, true);
        return doDecline(o, "STUDENT", reason);
    }

    /** The placement cell records the student's answer (e.g. given on paper). Skips the deadline check. */
    @Transactional
    public Offer recordResponse(Long id, boolean accept, String note, String staff) {
        Offer o = get(id);
        requirePending(o, false);
        if (note == null || note.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Add a note saying how the student answered");
        Offer r = accept ? doAccept(o, staff, note) : doDecline(o, staff, note);
        audit.log("OFFER_RECORDED", (accept ? "Accepted" : "Declined") + " for " + o.getStudent().getPrn() + ": " + o.getCompanyName() + " (" + note + ")");
        return r;
    }

    private void requirePending(Offer o, boolean checkDeadline) {
        if (o.getStatus() != Enums.OfferStatus.PENDING)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This offer is already " + o.getStatus().name().toLowerCase(Locale.ROOT));
        if (checkDeadline && o.getRespondBy() != null && o.getRespondBy().isBefore(LocalDateTime.now())) {
            expire(o);
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The deadline to answer this offer has passed. Contact the placement cell.");
        }
    }

    private Offer doAccept(Offer o, String by, String note) {
        Student s = o.getStudent();
        PolicyService.Policy p = policy.get();
        if (p.enabled() && policy.counts(o.getJobType())) {
            List<Offer> accepted = forStudent(s).stream()
                    .filter(x -> x.getStatus() == Enums.OfferStatus.ACCEPTED && policy.counts(x.getJobType())).toList();
            if (accepted.size() >= p.maxAcceptedOffers())
                throw new ResponseStatusException(HttpStatus.CONFLICT, "You have already accepted " + accepted.size() + " offer(s), the most the placement policy allows");
            Optional<Offer> best = accepted.stream().max(Comparator.comparing(x -> x.getTier().ordinal()));
            if (best.isPresent() && best.get().getTier().ordinal() >= o.getTier().ordinal())
                throw new ResponseStatusException(HttpStatus.CONFLICT, "You already accepted a " + PolicyService.label(best.get().getTier())
                        + " offer from " + best.get().getCompanyName() + ". You can only accept a higher-tier offer.");
        }
        o.setStatus(Enums.OfferStatus.ACCEPTED);
        o.setRespondedAt(LocalDateTime.now());
        o.setRespondedBy(by);
        o.setResponseNote(note);
        offers.save(o);
        placements.recordFromOffer(o);
        // Other pending offers at the same or a lower tier can no longer be accepted.
        if (p.enabled() && policy.counts(o.getJobType())) {
            for (Offer other : forStudent(s)) {
                if (other.getId().equals(o.getId()) || other.getStatus() != Enums.OfferStatus.PENDING || !policy.counts(other.getJobType())) continue;
                if (other.getTier().ordinal() <= o.getTier().ordinal()) {
                    other.setStatus(Enums.OfferStatus.DECLINED);
                    other.setRespondedAt(LocalDateTime.now());
                    other.setRespondedBy("SYSTEM");
                    other.setResponseNote("Closed automatically: accepted " + o.getCompanyName() + " offer");
                    offers.save(other);
                }
            }
        }
        notifications.notify(s, Enums.NotificationType.SELECTED,
                LocalizedText.of(Msg.of("offer.accepted.title", "company", o.getCompanyName()), Msg.of("offer.accepted.body", "role", o.getRole())), "/placements");
        audit.logAs("STUDENT".equals(by) ? s.getPrn() : by, "OFFER_ACCEPTED", o.getCompanyName() + " - " + o.getRole() + " (#" + o.getId() + ")");
        return o;
    }

    private Offer doDecline(Offer o, String by, String reason) {
        String r = reason == null ? "" : reason.trim();
        if (r.length() > 1000) r = r.substring(0, 1000);
        o.setStatus(Enums.OfferStatus.DECLINED);
        o.setRespondedAt(LocalDateTime.now());
        o.setRespondedBy(by);
        o.setResponseNote(r.isEmpty() ? null : r);
        offers.save(o);
        audit.logAs("STUDENT".equals(by) ? o.getStudent().getPrn() : by, "OFFER_DECLINED", o.getCompanyName() + " - " + o.getRole() + (r.isEmpty() ? "" : " (" + r + ")"));
        return o;
    }

    @Transactional
    public void expire(Offer o) {
        if (o.getStatus() != Enums.OfferStatus.PENDING) return;
        o.setStatus(Enums.OfferStatus.EXPIRED);
        o.setRespondedAt(LocalDateTime.now());
        o.setRespondedBy("SYSTEM");
        offers.save(o);
        notifications.notify(o.getStudent(), Enums.NotificationType.OFFER,
                LocalizedText.of(Msg.of("offer.expired.title", "company", o.getCompanyName()), Msg.of("offer.expired.body", "role", o.getRole())), "/offers");
        audit.logAs("system", "OFFER_EXPIRED", o.getCompanyName() + " - " + o.getStudent().getPrn());
    }

    /** Runs every few minutes: reminds students a day before the deadline and expires unanswered offers. */
    @Transactional
    public int sweep() {
        int n = 0;
        for (Offer o : offers.findByStatusAndRespondByBefore(Enums.OfferStatus.PENDING, LocalDateTime.now())) { expire(o); n++; }
        for (Offer o : offers.findByStatusAndRespondByBefore(Enums.OfferStatus.PENDING, LocalDateTime.now().plusHours(24))) {
            if (o.isReminderSent()) continue;
            o.setReminderSent(true);
            offers.save(o);
            notifications.notify(o.getStudent(), Enums.NotificationType.DEADLINE,
                    LocalizedText.of(Msg.of("offer.reminder.title", "company", o.getCompanyName()),
                            Msg.of("offer.reminder.body", "role", o.getRole(), "respondBy", o.getRespondBy().truncatedTo(java.time.temporal.ChronoUnit.MINUTES).toString())), "/offers");
        }
        return n;
    }

    @Transactional
    public Offer revoke(Long id, String reason) {
        Offer o = get(id);
        if (reason == null || reason.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Give a reason");
        if (o.getStatus() == Enums.OfferStatus.REVOKED) return o;
        boolean wasAccepted = o.getStatus() == Enums.OfferStatus.ACCEPTED;
        o.setStatus(Enums.OfferStatus.REVOKED);
        o.setResponseNote(reason.trim());
        o.setRespondedAt(LocalDateTime.now());
        offers.save(o);
        if (wasAccepted) placements.removeForOffer(o);
        notifications.notify(o.getStudent(), Enums.NotificationType.OFFER,
                LocalizedText.of(Msg.of("offer.withdrawn.title", "company", o.getCompanyName()),
                        Msg.of("offer.withdrawn.body", "role", o.getRole()), Msg.of("seg.reason", "reason", reason.trim())), "/offers");
        audit.log("OFFER_REVOKED", o.getCompanyName() + " - " + o.getStudent().getPrn() + " (" + reason.trim() + ")");
        return o;
    }

    public record OfferUpdate(LocalDateTime respondBy, Double packageLpa, Integer stipendPerMonth, String location, LocalDateTime joiningDate, Enums.OfferTier tier) {}

    @Transactional
    public Offer update(Long id, OfferUpdate u) {
        Offer o = get(id);
        if (u.respondBy() != null) {
            if (o.getStatus() != Enums.OfferStatus.PENDING) throw new ResponseStatusException(HttpStatus.CONFLICT, "Only an unanswered offer's deadline can change");
            if (u.respondBy().isBefore(LocalDateTime.now())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The deadline must be in the future");
            o.setRespondBy(u.respondBy());
            o.setReminderSent(false);
        }
        if (u.packageLpa() != null) o.setPackageLpa(u.packageLpa());
        if (u.stipendPerMonth() != null) o.setStipendPerMonth(u.stipendPerMonth());
        if (u.location() != null) o.setLocation(u.location());
        if (u.joiningDate() != null) o.setJoiningDate(u.joiningDate());
        if (u.tier() != null) o.setTier(u.tier());
        audit.log("OFFER_UPDATED", o.getCompanyName() + " - " + o.getStudent().getPrn());
        return offers.save(o);
    }

    @Transactional
    public Offer attachLetter(Long id, MultipartFile file) {
        Offer o = get(id);
        String old = o.getLetterStorageKey();
        o.setLetterStorageKey(storage.storePrivate(file));
        o.setLetterFileName(file.getOriginalFilename() == null ? "offer-letter" : file.getOriginalFilename().replaceAll("[^A-Za-z0-9._ -]", "_"));
        o.setLetterContentType(file.getContentType());
        offers.save(o);
        if (old != null) storage.deletePrivate(old);
        notifications.notify(o.getStudent(), Enums.NotificationType.OFFER,
                LocalizedText.of(Msg.of("offer.letter.title", "company", o.getCompanyName()), Msg.of("offer.letter.body", "role", o.getRole())), "/offers");
        audit.log("OFFER_LETTER", o.getCompanyName() + " - " + o.getStudent().getPrn());
        return o;
    }

    public byte[] letter(Offer o) {
        if (o.getLetterStorageKey() == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No offer letter uploaded yet");
        return storage.readPrivate(o.getLetterStorageKey());
    }
}
