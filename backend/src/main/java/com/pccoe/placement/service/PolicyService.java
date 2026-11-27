package com.pccoe.placement.service;

import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.DebarmentRepository;
import com.pccoe.placement.repo.OfferRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * The college placement policy ("one student, one job" with Dream / Super Dream upgrades) and debarment checks.
 * Settings are stored in app_settings so the placement cell can change them without a restart.
 */
@Service
public class PolicyService {
    public record Policy(boolean enabled, double dreamMinLpa, double superDreamMinLpa, int maxAcceptedOffers,
                         boolean declinedCountsAsPlaced, boolean internshipsExempt, int offerResponseDays,
                         int noShowLimit, int noShowDebarDays,
                         /* Minimum % of compulsory training sessions attended to register for drives (0 = off). */
                         int trainingMinPercent, boolean trainingIncludesInternships) {}

    /** What a student currently holds, for policy decisions. */
    public record Standing(Offer highestHeld, int acceptedCount, Debarment debarment) {}

    static final String KEY = "policy.";
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    @org.springframework.context.annotation.Lazy
    private TrainingService training;
    private final SettingsService settings;
    private final OfferRepository offers;
    private final DebarmentRepository debarments;

    public PolicyService(SettingsService settings, OfferRepository offers, DebarmentRepository debarments) {
        this.settings = settings;
        this.offers = offers;
        this.debarments = debarments;
    }

    public Policy get() {
        return new Policy(
                bool("enabled", true), dbl("dreamMinLpa", 8.0), dbl("superDreamMinLpa", 15.0), num("maxAcceptedOffers", 2),
                bool("declinedCountsAsPlaced", true), bool("internshipsExempt", true), num("offerResponseDays", 3),
                num("noShowLimit", 2), num("noShowDebarDays", 30), num("trainingMinPercent", 0), bool("trainingIncludesInternships", false));
    }

    public Policy save(Policy p) {
        if (p.dreamMinLpa() <= 0 || p.superDreamMinLpa() <= p.dreamMinLpa())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Super Dream must start above Dream, and both above 0");
        if (p.maxAcceptedOffers() < 1 || p.maxAcceptedOffers() > 5)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Accepted offers per student must be 1 to 5");
        if (p.offerResponseDays() < 1 || p.offerResponseDays() > 30)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Days to answer an offer must be 1 to 30");
        if (p.noShowLimit() < 0 || p.noShowLimit() > 10 || p.noShowDebarDays() < 1 || p.noShowDebarDays() > 365)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missed-drive limit must be 0 to 10 and debarment 1 to 365 days");
        if (p.trainingMinPercent() < 0 || p.trainingMinPercent() > 100)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Training attendance must be 0 to 100%");
        settings.set(KEY + "trainingMinPercent", String.valueOf(p.trainingMinPercent()));
        settings.set(KEY + "trainingIncludesInternships", String.valueOf(p.trainingIncludesInternships()));
        settings.set(KEY + "enabled", String.valueOf(p.enabled()));
        settings.set(KEY + "dreamMinLpa", String.valueOf(p.dreamMinLpa()));
        settings.set(KEY + "superDreamMinLpa", String.valueOf(p.superDreamMinLpa()));
        settings.set(KEY + "maxAcceptedOffers", String.valueOf(p.maxAcceptedOffers()));
        settings.set(KEY + "declinedCountsAsPlaced", String.valueOf(p.declinedCountsAsPlaced()));
        settings.set(KEY + "internshipsExempt", String.valueOf(p.internshipsExempt()));
        settings.set(KEY + "offerResponseDays", String.valueOf(p.offerResponseDays()));
        settings.set(KEY + "noShowLimit", String.valueOf(p.noShowLimit()));
        settings.set(KEY + "noShowDebarDays", String.valueOf(p.noShowDebarDays()));
        return get();
    }

    // ------------------------------------------------------------------ tiers

    public Enums.OfferTier tierOf(Double packageLpa) {
        Policy p = get();
        if (packageLpa == null) return Enums.OfferTier.REGULAR;
        if (packageLpa + 1e-9 >= p.superDreamMinLpa()) return Enums.OfferTier.SUPER_DREAM;
        if (packageLpa + 1e-9 >= p.dreamMinLpa()) return Enums.OfferTier.DREAM;
        return Enums.OfferTier.REGULAR;
    }

    public Enums.OfferTier tierOf(Opportunity o) {
        return o.getTierOverride() != null ? o.getTierOverride() : tierOf(o.getPackageLpa());
    }

    /** Job types the policy applies to. Plain internships are exempt by default. */
    public boolean counts(Enums.JobType t) {
        return t != Enums.JobType.INTERNSHIP || !get().internshipsExempt();
    }

    public static String label(Enums.OfferTier t) {
        return switch (t) { case REGULAR -> "Regular"; case DREAM -> "Dream"; case SUPER_DREAM -> "Super Dream"; };
    }

    // ------------------------------------------------------------------ student standing

    public Optional<Debarment> activeDebarment(Student s) {
        if (s.getId() == null) return Optional.empty();
        return debarments.findByStudent_IdOrderByCreatedAtDesc(s.getId()).stream().filter(Debarment::isActive).findFirst();
    }

    public Standing standing(Student s) {
        if (s.getId() == null) return new Standing(null, 0, null);
        Policy p = get();
        Offer best = null;
        int accepted = 0;
        for (Offer o : offers.findByStudent_IdOrderByIssuedAtDesc(s.getId())) {
            if (!counts(o.getJobType())) continue;
            boolean holds = o.getStatus() == Enums.OfferStatus.ACCEPTED
                    || (p.declinedCountsAsPlaced() && (o.getStatus() == Enums.OfferStatus.DECLINED || o.getStatus() == Enums.OfferStatus.EXPIRED));
            if (o.getStatus() == Enums.OfferStatus.ACCEPTED) accepted++;
            if (holds && (best == null || o.getTier().ordinal() > best.getTier().ordinal())) best = o;
        }
        return new Standing(best, accepted, activeDebarment(s).orElse(null));
    }

    /** Extra eligibility rows for the policy and debarments (empty when nothing applies). */
    public List<EligibilityService.Check> checks(Student s, Opportunity o) {
        List<EligibilityService.Check> out = new ArrayList<>();
        Standing st = standing(s);
        if (st.debarment() != null) {
            Debarment d = st.debarment();
            String until = d.getUntil() == null ? "until the placement cell lifts it" : "until " + d.getUntil().format(DateTimeFormatter.ofPattern("d MMM yyyy"));
            out.add(new EligibilityService.Check("Debarment", "Not debarred", "Debarred " + until + ": " + d.getReason(), false));
        }
        Policy p = get();
        if (p.trainingMinPercent() > 0 && training != null
                && (p.trainingIncludesInternships() || o.getJobType() != Enums.JobType.INTERNSHIP)) {
            TrainingService.Attendance a = training.attendance(s);
            if (a.held() > 0)   // nothing to judge until at least one compulsory session has taken place
                out.add(new EligibilityService.Check("Training attendance", "At least " + p.trainingMinPercent() + "% of compulsory sessions",
                        a.percent() + "% (" + a.attended() + " of " + a.held() + ")", a.percent() >= p.trainingMinPercent()));
        }
        if (!p.enabled() || !counts(o.getJobType())) return out;
        if (st.acceptedCount() >= p.maxAcceptedOffers()) {
            out.add(new EligibilityService.Check("Placement policy", "At most " + p.maxAcceptedOffers() + " accepted offers",
                    st.acceptedCount() + " accepted", false));
        } else if (st.highestHeld() != null) {
            Offer h = st.highestHeld();
            Enums.OfferTier need = tierOf(o);
            String held = (h.getStatus() == Enums.OfferStatus.ACCEPTED ? "Accepted " : h.getStatus() == Enums.OfferStatus.DECLINED ? "Declined " : "Unanswered ")
                    + label(h.getTier()) + " offer from " + h.getCompanyName();
            String required = need == Enums.OfferTier.REGULAR ? "No offer yet (this is a Regular job)"
                    : "No offer, or best offer below " + label(need) + " (this is a " + label(need) + " job)";
            out.add(new EligibilityService.Check("Placement policy", required, held, need.ordinal() > h.getTier().ordinal()));
        }
        return out;
    }

    private boolean bool(String k, boolean d) { return Boolean.parseBoolean(settings.get(KEY + k, String.valueOf(d))); }
    private int num(String k, int d) { try { return Integer.parseInt(settings.get(KEY + k, String.valueOf(d))); } catch (NumberFormatException e) { return d; } }
    private double dbl(String k, double d) { try { return Double.parseDouble(settings.get(KEY + k, String.valueOf(d))); } catch (NumberFormatException e) { return d; } }
}
