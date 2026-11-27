package com.pccoe.placement.i18n;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Notification and email wording in English, Marathi and Hindi. Students choose their language on the portal
 * (stored on their profile); emails, phone notifications and the in-app list then use it.
 * A key missing in Marathi or Hindi falls back to English, so a new message can be added in English first.
 */
public final class Messages {
    private Messages() {}

    public static final List<String> LANGUAGES = List.of("en", "mr", "hi");
    private static final Map<String, Map<String, String>> T = new HashMap<>();
    static { for (String l : LANGUAGES) T.put(l, new HashMap<>()); }

    private static void m(String key, String en, String mr, String hi) {
        T.get("en").put(key, en);
        T.get("mr").put(key, mr);
        T.get("hi").put(key, hi);
    }

    static {
        // ---- new drives
        m("drive.new.title", "New opportunity: {company}", "नवीन संधी: {company}", "नया अवसर: {company}");
        m("internship.new.title", "New internship: {company}", "नवीन इंटर्नशिप: {company}", "नई इंटर्नशिप: {company}");
        m("seg.role", "{role}.", "{role}.", "{role}।");
        m("seg.package", "Package {lpa} LPA.", "पॅकेज {lpa} LPA.", "पैकेज {lpa} LPA।");
        m("seg.stipend", "Stipend ₹{amount} a month.", "स्टायपेंड ₹{amount} दरमहा.", "स्टाइपेंड ₹{amount} प्रति माह।");
        m("seg.location", "Location: {location}.", "ठिकाण: {location}.", "स्थान: {location}।");
        m("seg.registerBy", "Register before {deadline}.", "{deadline} पूर्वी नोंदणी करा.", "{deadline} से पहले पंजीकरण करें।");
        // ---- deadline reminders
        m("deadline.title.7D", "{company}: registration closes in 7 days", "{company}: नोंदणी 7 दिवसांत बंद होईल", "{company}: पंजीकरण 7 दिनों में बंद होगा");
        m("deadline.title.3D", "{company}: registration closes in 3 days", "{company}: नोंदणी 3 दिवसांत बंद होईल", "{company}: पंजीकरण 3 दिनों में बंद होगा");
        m("deadline.title.24H", "{company}: registration closes tomorrow", "{company}: नोंदणी उद्या बंद होईल", "{company}: पंजीकरण कल बंद होगा");
        m("deadline.title.2H", "{company}: registration closes soon", "{company}: नोंदणी लवकरच बंद होईल", "{company}: पंजीकरण जल्द ही बंद होगा");
        // ---- applications
        m("registered.title", "Registered: {company}", "नोंदणी झाली: {company}", "पंजीकरण हो गया: {company}");
        m("registered.body", "Your registration for {role} was recorded with the resume \"{resume}\".",
                "{role} साठी तुमची नोंदणी \"{resume}\" या रेझ्युमेसह झाली आहे.",
                "{role} के लिए आपका पंजीकरण \"{resume}\" रिज़्यूमे के साथ दर्ज हो गया है।");
        m("status.title", "{company}: {status}", "{company}: {status}", "{company}: {status}");
        m("status.body", "{role}: your application status is now {status}.", "{role}: तुमच्या अर्जाची स्थिती आता \"{status}\" आहे.",
                "{role}: आपके आवेदन की स्थिति अब \"{status}\" है।");
        m("status.REGISTERED", "registered", "नोंदणीकृत", "पंजीकृत");
        m("status.SHORTLISTED", "shortlisted", "शॉर्टलिस्ट", "शॉर्टलिस्ट");
        m("status.TEST", "test round", "चाचणी फेरी", "टेस्ट राउंड");
        m("status.TECHNICAL_INTERVIEW", "technical interview", "तांत्रिक मुलाखत", "तकनीकी इंटरव्यू");
        m("status.HR_INTERVIEW", "HR interview", "HR मुलाखत", "HR इंटरव्यू");
        m("status.SELECTED", "selected", "निवड झाली", "चयनित");
        m("status.REJECTED", "not selected", "निवड झाली नाही", "चयन नहीं हुआ");
        m("status.WAITLISTED", "waitlisted", "प्रतीक्षा यादीत", "प्रतीक्षा सूची में");
        m("status.JOINED", "joined", "रुजू", "जॉइन किया");
        m("seg.note", "Note: {note}", "टीप: {note}", "टिप्पणी: {note}");
        m("seg.reason", "Reason: {reason}", "कारण: {reason}", "कारण: {reason}");
        m("seg.text", "{text}", "{text}", "{text}");
        // ---- offers and selection
        m("offer.issued.title", "Congratulations! Offer from {company}", "अभिनंदन! {company} कडून ऑफर", "बधाई हो! {company} से ऑफ़र");
        m("offer.issued.body", "You have been selected for {role}. Accept or decline the offer by {respondBy}. If you don't answer, it counts as declined.",
                "{role} साठी तुमची निवड झाली आहे. {respondBy} पर्यंत ऑफर स्वीकारा किंवा नाकारा. उत्तर न दिल्यास ऑफर नाकारली असे मानले जाईल.",
                "{role} के लिए आपका चयन हुआ है। {respondBy} तक ऑफ़र स्वीकार या अस्वीकार करें। जवाब न देने पर इसे अस्वीकार माना जाएगा।");
        m("offer.accepted.title", "Offer accepted: {company}", "ऑफर स्वीकारली: {company}", "ऑफ़र स्वीकार किया: {company}");
        m("offer.accepted.body", "Your acceptance of {role} is recorded. Your placement poster is ready in My Placements.",
                "{role} ची तुमची स्वीकृती नोंदवली आहे. तुमचे प्लेसमेंट पोस्टर 'माझे प्लेसमेंट' मध्ये तयार आहे.",
                "{role} की आपकी स्वीकृति दर्ज हो गई है। आपका प्लेसमेंट पोस्टर 'मेरे प्लेसमेंट' में तैयार है।");
        m("offer.expired.title", "Offer expired: {company}", "ऑफरची मुदत संपली: {company}", "ऑफ़र की समय-सीमा समाप्त: {company}");
        m("offer.expired.body", "You didn't answer the {role} offer by the deadline, so it is treated as declined.",
                "{role} ऑफरला मुदतीत उत्तर न दिल्याने ती नाकारली असे मानले आहे.",
                "आपने {role} ऑफ़र का समय-सीमा तक जवाब नहीं दिया, इसलिए इसे अस्वीकार माना गया है।");
        m("offer.reminder.title", "Answer your {company} offer", "{company} च्या ऑफरला उत्तर द्या", "{company} के ऑफ़र का जवाब दें");
        m("offer.reminder.body", "The offer for {role} must be accepted or declined by {respondBy}.",
                "{role} ची ऑफर {respondBy} पर्यंत स्वीकारा किंवा नाकारा.", "{role} का ऑफ़र {respondBy} तक स्वीकार या अस्वीकार करें।");
        m("offer.withdrawn.title", "Offer withdrawn: {company}", "ऑफर मागे घेतली: {company}", "ऑफ़र वापस लिया गया: {company}");
        m("offer.withdrawn.body", "The {role} offer was withdrawn.", "{role} ची ऑफर मागे घेण्यात आली.", "{role} का ऑफ़र वापस ले लिया गया।");
        m("offer.letter.title", "Offer letter uploaded: {company}", "ऑफर लेटर उपलब्ध: {company}", "ऑफ़र लेटर उपलब्ध: {company}");
        m("offer.letter.body", "Your offer letter for {role} is ready to download.", "{role} चे तुमचे ऑफर लेटर डाउनलोडसाठी तयार आहे.",
                "{role} का आपका ऑफ़र लेटर डाउनलोड के लिए तैयार है।");
        m("selected.title", "Congratulations! Selected at {company}", "अभिनंदन! {company} मध्ये निवड", "बधाई हो! {company} में चयन");
        m("selected.body", "You have been selected for {role}. Your placement poster is ready in My Placements.",
                "{role} साठी तुमची निवड झाली आहे. तुमचे प्लेसमेंट पोस्टर 'माझे प्लेसमेंट' मध्ये तयार आहे.",
                "{role} के लिए आपका चयन हुआ है। आपका प्लेसमेंट पोस्टर 'मेरे प्लेसमेंट' में तैयार है।");
        // ---- training
        m("training.new.title", "Training: {title}", "प्रशिक्षण: {title}", "प्रशिक्षण: {title}");
        m("seg.time", "{start} to {end}.", "{start} ते {end}.", "{start} से {end} तक।");
        m("seg.venue", "Venue: {venue}.", "स्थळ: {venue}.", "स्थान: {venue}।");
        m("seg.trainingCounts", "Attendance counts towards placement eligibility.", "या सत्रातील उपस्थिती प्लेसमेंट पात्रतेसाठी मोजली जाते.",
                "इस सत्र की उपस्थिति प्लेसमेंट पात्रता में गिनी जाती है।");
        m("training.cancelled.title", "Cancelled: {title}", "रद्द: {title}", "रद्द: {title}");
        m("training.cancelled.body", "The session on {start} will not take place.", "{start} रोजीचे सत्र होणार नाही.", "{start} का सत्र नहीं होगा।");
        // ---- debarment, slots, live status, help desk
        m("debarment.on.title", "You can't register for drives for now", "सध्या तुम्ही ड्राइव्हसाठी नोंदणी करू शकत नाही", "फ़िलहाल आप ड्राइव के लिए पंजीकरण नहीं कर सकते");
        m("seg.until", "This lasts until {until}.", "हे {until} पर्यंत लागू आहे.", "यह {until} तक लागू है।");
        m("seg.contactCell", "Contact the placement cell if you think this is a mistake.", "ही चूक आहे असे वाटल्यास प्लेसमेंट सेलशी संपर्क साधा.",
                "अगर आपको लगता है कि यह गलती है, तो प्लेसमेंट सेल से संपर्क करें।");
        m("debarment.lifted.title", "You can register for drives again", "तुम्ही पुन्हा ड्राइव्हसाठी नोंदणी करू शकता", "अब आप फिर से ड्राइव के लिए पंजीकरण कर सकते हैं");
        m("debarment.lifted.body", "The placement cell lifted your debarment.", "प्लेसमेंट सेलने तुमच्यावरील बंदी उठवली आहे.", "प्लेसमेंट सेल ने आपकी रोक हटा दी है।");
        m("slot.cancelled.title", "Pick a new interview slot: {company}", "नवीन मुलाखत वेळ निवडा: {company}", "नया इंटरव्यू स्लॉट चुनें: {company}");
        m("slot.cancelled.body", "Your slot at {start} was cancelled. Choose another in My Applications.",
                "{start} ची तुमची वेळ रद्द झाली. 'माझे अर्ज' मध्ये दुसरी वेळ निवडा.", "{start} का आपका स्लॉट रद्द हो गया। 'मेरे आवेदन' में दूसरा स्लॉट चुनें।");
        m("panel.title", "{company}: your interview panel is {panel}", "{company}: तुमचे मुलाखत पॅनेल {panel}", "{company}: आपका इंटरव्यू पैनल {panel}");
        m("panel.room", "Room: {room}.", "खोली: {room}.", "कमरा: {room}।");
        m("panel.time", "Panels start at {time}.", "पॅनेल {time} वाजता सुरू होतील.", "पैनल {time} पर शुरू होंगे।");
        m("panel.later", "The room and time will be shared soon.", "खोली आणि वेळ लवकरच कळवली जाईल.", "कमरा और समय जल्द बताया जाएगा।");
        m("live.title", "{company} drive: {status}", "{company} ड्राइव्ह: {status}", "{company} ड्राइव: {status}");
        m("live.body", "Live update for {role}.", "{role} साठी ताजी माहिती.", "{role} के लिए ताज़ा अपडेट।");
        m("helpdesk.reply.title", "Reply to your query: {subject}", "तुमच्या प्रश्नाला उत्तर: {subject}", "आपके प्रश्न का उत्तर: {subject}");
        // ---- email framing and the daily summary
        m("email.greeting", "Hi {name},", "नमस्कार {name},", "नमस्ते {name},");
        m("email.open", "Open in the placement portal: {url}", "प्लेसमेंट पोर्टलवर पाहा: {url}", "प्लेसमेंट पोर्टल पर देखें: {url}");
        m("email.settings", "You can choose which emails you get under Notifications → Settings.",
                "कोणते ईमेल हवेत ते 'सूचना' पानावर निवडा.", "कौन-से ईमेल चाहिए, यह 'सूचनाएँ' पेज पर चुनें।");
        m("email.signature", "Training & Placement Cell", "प्रशिक्षण व प्लेसमेंट विभाग", "प्रशिक्षण एवं प्लेसमेंट विभाग");
        m("digest.subject", "Your daily summary: {count} updates", "तुमचा दैनिक सारांश: {count} अपडेट्स", "आपका दैनिक सारांश: {count} अपडेट");
        m("digest.subject.one", "Your daily summary: 1 update", "तुमचा दैनिक सारांश: 1 अपडेट", "आपका दैनिक सारांश: 1 अपडेट");
        m("digest.intro", "Here is what happened on the placement portal since your last summary.",
                "मागील सारांशानंतर प्लेसमेंट पोर्टलवर काय नवीन आहे ते येथे आहे.", "पिछले सारांश के बाद प्लेसमेंट पोर्टल पर क्या नया हुआ, यह रहा।");
        m("digest.NEW_DRIVES", "New drives and internships", "नवीन ड्राइव्ह आणि इंटर्नशिप", "नई ड्राइव और इंटर्नशिप");
        m("digest.DEADLINES", "Deadlines", "अंतिम मुदती", "अंतिम तिथियाँ");
        m("digest.ANNOUNCEMENTS", "Announcements", "घोषणा", "घोषणाएँ");
        m("digest.OTHER", "Other updates", "इतर अपडेट्स", "अन्य अपडेट");
        m("digest.footer.urgent", "Offers, interview rounds and account messages are always emailed straight away.",
                "ऑफर, मुलाखत फेऱ्या आणि खात्याशी संबंधित संदेश नेहमी लगेच ईमेल केले जातात.",
                "ऑफ़र, इंटरव्यू राउंड और खाते से जुड़े संदेश हमेशा तुरंत ईमेल किए जाते हैं।");
        m("digest.footer.switch", "To get every email at once instead of this summary, go to Notifications → Settings.",
                "हा सारांश न घेता प्रत्येक ईमेल लगेच हवा असल्यास 'सूचना' पानावर बदला.",
                "इस सारांश के बजाय हर ईमेल तुरंत पाने के लिए 'सूचनाएँ' पेज पर बदलें।");
    }

    public static String lang(String l) { return l != null && LANGUAGES.contains(l) ? l : "en"; }

    private static final Pattern VAR = Pattern.compile("\\{(\\w+)}");

    public static String render(Msg msg, String lang) {
        if (msg == null) return "";
        String l = lang(lang);
        String tpl = T.get(l).getOrDefault(msg.key(), T.get("en").get(msg.key()));
        if (tpl == null) return msg.args().getOrDefault("text", msg.key());
        Matcher m = VAR.matcher(tpl);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String v = msg.args().get(m.group(1));
            m.appendReplacement(out, Matcher.quoteReplacement(value(v, l)));
        }
        m.appendTail(out);
        return out.toString();
    }

    public static String text(String key, String lang, Object... kv) { return render(Msg.of(key, kv), lang); }

    private static final Map<String, Locale> LOCALES = Map.of("en", Locale.forLanguageTag("en-IN"), "mr", Locale.forLanguageTag("mr-IN"), "hi", Locale.forLanguageTag("hi-IN"));

    /** "@key" -> that key's text; ISO date / time -> local format; anything else unchanged. */
    static String value(String v, String lang) {
        if (v == null) return "";
        if (v.startsWith("@")) return render(new Msg(v.substring(1), Map.of()), lang);
        Locale loc = LOCALES.get(lang);
        try {
            if (v.matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}(:\\d{2}(\\.\\d+)?)?"))
                return DateTimeFormatter.ofPattern("d MMMM, h:mm a", loc).format(LocalDateTime.parse(v));
            if (v.matches("\\d{4}-\\d{2}-\\d{2}"))
                return DateTimeFormatter.ofPattern("d MMMM yyyy", loc).format(LocalDate.parse(v));
            if (v.matches("\\d{2}:\\d{2}"))
                return DateTimeFormatter.ofPattern("h:mm a", loc).format(LocalTime.parse(v));
        } catch (Exception ignored) { /* not a date after all */ }
        return v;
    }

    /** Keys that have no Marathi or Hindi text (for the test that keeps the catalogue complete). */
    public static Set<String> missing(String lang) {
        Set<String> s = new TreeSet<>(T.get("en").keySet());
        s.removeIf(k -> T.get(lang).containsKey(k));
        return s;
    }
}
