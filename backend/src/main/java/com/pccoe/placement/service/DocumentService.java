package com.pccoe.placement.service;

import com.pccoe.placement.model.Enums;
import com.pccoe.placement.model.Student;
import com.pccoe.placement.model.StudentDocument;
import com.pccoe.placement.repo.ApplicationRepository;
import com.pccoe.placement.repo.DocumentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

/** Student document vault. Every lookup is scoped to the owning student. */
@Service
public class DocumentService {
    public static final int MAX_RESUMES = 5;

    private final DocumentRepository documents;
    private final ApplicationRepository applications;
    private final StorageService storage;
    private final AuditService audit;

    public DocumentService(DocumentRepository documents, ApplicationRepository applications,
                           StorageService storage, AuditService audit) {
        this.documents = documents;
        this.applications = applications;
        this.storage = storage;
        this.audit = audit;
    }

    public List<StudentDocument> list(Student s) {
        return documents.findByStudentIdOrderByUploadedAtDesc(s.getId());
    }

    public StudentDocument own(Student s, Long id) {
        return documents.findByIdAndStudentId(id, s.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found"));
    }

    @Transactional
    public StudentDocument upload(Student s, MultipartFile file, Enums.DocumentCategory category, String docType, String label) {
        if (category == null) category = Enums.DocumentCategory.OTHER;
        List<StudentDocument> existingResumes = documents.findByStudentIdAndCategory(s.getId(), Enums.DocumentCategory.RESUME);
        if (category == Enums.DocumentCategory.RESUME && existingResumes.size() >= MAX_RESUMES)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You can keep up to " + MAX_RESUMES + " resumes. Replace or delete one first.");
        String key = storage.storePrivate(file);
        StudentDocument d = new StudentDocument();
        d.setStudent(s);
        d.setCategory(category);
        d.setDocType(docType == null || docType.isBlank() ? (category == Enums.DocumentCategory.RESUME ? "Resume" : "Other") : docType);
        d.setLabel(label == null || label.isBlank() ? cleanName(file.getOriginalFilename()) : label.trim());
        d.setFileName(cleanName(file.getOriginalFilename()));
        d.setContentType(file.getContentType());
        d.setSizeBytes(file.getSize());
        d.setStorageKey(key);
        d.setDefaultResume(category == Enums.DocumentCategory.RESUME && existingResumes.isEmpty());
        if (category == Enums.DocumentCategory.RESUME) d.setVerificationStatus(Enums.VerificationStatus.VERIFIED);
        return documents.save(d);
    }

    @Transactional
    public StudentDocument replace(Student s, Long id, MultipartFile file) {
        StudentDocument d = own(s, id);
        String newKey = storage.storePrivate(file);
        storage.deletePrivate(d.getStorageKey());
        d.setStorageKey(newKey);
        d.setFileName(cleanName(file.getOriginalFilename()));
        d.setContentType(file.getContentType());
        d.setSizeBytes(file.getSize());
        d.setUploadedAt(LocalDateTime.now());
        if (d.getCategory() != Enums.DocumentCategory.RESUME) d.setVerificationStatus(Enums.VerificationStatus.PENDING);
        return documents.save(d);
    }

    @Transactional
    public void delete(Student s, Long id) {
        StudentDocument d = own(s, id);
        // Keep the link from past applications intact by detaching the resume reference.
        applications.findByResumeId(d.getId()).forEach(a -> { a.setResume(null); applications.save(a); });
        storage.deletePrivate(d.getStorageKey());
        documents.delete(d);
        if (d.isDefaultResume()) {
            documents.findByStudentIdAndCategory(s.getId(), Enums.DocumentCategory.RESUME).stream().findFirst()
                    .ifPresent(r -> { r.setDefaultResume(true); documents.save(r); });
        }
    }

    @Transactional
    public StudentDocument setDefault(Student s, Long id) {
        StudentDocument d = own(s, id);
        if (d.getCategory() != Enums.DocumentCategory.RESUME)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only resumes can be default");
        for (StudentDocument r : documents.findByStudentIdAndCategory(s.getId(), Enums.DocumentCategory.RESUME)) {
            r.setDefaultResume(r.getId().equals(id));
            documents.save(r);
        }
        return d;
    }

    public byte[] read(StudentDocument d) {
        return storage.readPrivate(d.getStorageKey());
    }

    // -------- admin verification
    public List<StudentDocument> pending() {
        return documents.findByVerificationStatusOrderByUploadedAtAsc(Enums.VerificationStatus.PENDING);
    }

    @Transactional
    public StudentDocument verify(Long id, Enums.VerificationStatus status) {
        StudentDocument d = documents.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        d.setVerificationStatus(status);
        audit.log("DOCUMENT_VERIFY", "#" + id + " -> " + status);
        return documents.save(d);
    }

    public StudentDocument getAny(Long id) {
        return documents.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private static String cleanName(String n) {
        if (n == null) return "file";
        String base = n.replace('\\', '/');
        base = base.substring(base.lastIndexOf('/') + 1);
        return base.replaceAll("[^A-Za-z0-9._ ()-]", "_");
    }
}
