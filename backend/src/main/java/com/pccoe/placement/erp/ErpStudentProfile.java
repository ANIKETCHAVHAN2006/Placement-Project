package com.pccoe.placement.erp;

/** Student data returned by the college ERP after successful authentication. */
public record ErpStudentProfile(
        String prn,
        String name,
        String email,
        String mobile,
        String college,
        String department,
        String course,
        Integer currentYear,
        Integer passoutYear,
        String batch,
        Double cgpa,
        Double percentage,
        Integer totalBacklogs,
        Integer activeBacklogs,
        Boolean diplomaHolder,
        String gender,
        String photoUrl) {
}
