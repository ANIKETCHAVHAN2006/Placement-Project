package com.pccoe.placement;

import com.pccoe.placement.model.Placement;
import com.pccoe.placement.model.Student;
import com.pccoe.placement.service.PublicSiteService;

import java.util.List;

/** Exposes the package-private statistics function to tests in another package. */
final class PublicSiteServiceAccess {
    static PublicSiteService.Stats stats(List<Student> s, List<Placement> p, int batch, String dept) {
        try {
            var m = PublicSiteService.class.getDeclaredMethod("stats", List.class, List.class, int.class, String.class);
            m.setAccessible(true);
            return (PublicSiteService.Stats) m.invoke(null, s, p, batch, dept);
        } catch (Exception e) { throw new RuntimeException(e); }
    }
}
