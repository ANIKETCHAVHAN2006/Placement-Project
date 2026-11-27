package com.pccoe.placement.web;

import com.pccoe.placement.model.Placement;
import com.pccoe.placement.repo.PlacementRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.*;

/** Placement gallery for logged-in users. Exposes only the poster fields - never contact or academic data. */
@RestController
public class GalleryController {
    private final PlacementRepository placements;

    public GalleryController(PlacementRepository placements) {
        this.placements = placements;
    }

    /** "Our Placed Students" - only name, department, company + logo, package, location, year. */
    @GetMapping("/api/gallery")
    public List<Map<String, Object>> gallery() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Placement p : placements.findByShowInGalleryTrueOrderByCreatedAtDesc()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", p.getId());
            m.put("studentName", p.getStudentName());
            m.put("department", p.getDepartment());
            m.put("companyName", p.getCompanyName());
            m.put("companyLogo", p.getCompany() == null ? null : p.getCompany().getLogoUrl());
            m.put("packageLpa", p.getPackageLpa());
            m.put("stipendPerMonth", p.getStipendPerMonth());
            m.put("jobType", p.getJobType());
            m.put("location", p.getLocation());
            m.put("passoutYear", p.getPassoutYear());
            m.put("academicYear", p.getAcademicYear());
            out.add(m);
        }
        return out;
    }

}
