package com.pccoe.placement.erp;

import java.util.Optional;

/**
 * Integration point for the college ERP.
 * <p>
 * Implementations:
 * <ul>
 *   <li>{@link MockErpClient} (app.erp.mode=mock) - demo mode backed by seeded students.</li>
 *   <li>{@link HttpErpClient} (app.erp.mode=http) - calls the real ERP REST API. Adjust the
 *       request/response mapping to match the ERP vendor's API once it is available.</li>
 * </ul>
 * The portal never stores ERP passwords; it only stores the profile returned by the ERP.
 */
public interface ErpClient {
    /** Verifies credentials with the ERP and returns the student profile, or empty if invalid. */
    Optional<ErpStudentProfile> authenticate(String prn, String password);

    /** Re-fetches a profile (e.g. nightly sync of CGPA/backlogs). */
    Optional<ErpStudentProfile> fetchProfile(String prn);
}
