package com.pccoe.placement.erp;

import com.pccoe.placement.model.Student;
import com.pccoe.placement.repo.StudentRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

/** Demo ERP: any seeded student PRN can log in with the configured demo password. */
@Component
@ConditionalOnProperty(name = "app.erp.mode", havingValue = "mock", matchIfMissing = true)
public class MockErpClient implements ErpClient {
    private final StudentRepository students;
    private final String demoPassword;

    public MockErpClient(StudentRepository students, @Value("${app.erp.mock-password}") String demoPassword) {
        this.students = students;
        this.demoPassword = demoPassword;
    }

    @Override
    public Optional<ErpStudentProfile> authenticate(String prn, String password) {
        if (password == null || !MessageDigest.isEqual(password.getBytes(StandardCharsets.UTF_8),
                demoPassword.getBytes(StandardCharsets.UTF_8))) {
            return Optional.empty();
        }
        return fetchProfile(prn);
    }

    @Override
    public Optional<ErpStudentProfile> fetchProfile(String prn) {
        return students.findByPrnIgnoreCase(prn).map(MockErpClient::toProfile);
    }

    static ErpStudentProfile toProfile(Student s) {
        return new ErpStudentProfile(s.getPrn(), s.getName(), s.getEmail(), s.getMobile(), s.getCollege(),
                s.getDepartment(), s.getCourse(), s.getCurrentYear(), s.getPassoutYear(), s.getBatch(),
                s.getCgpa(), s.getPercentage(), s.getTotalBacklogs(), s.getActiveBacklogs(),
                s.isDiplomaHolder(), s.getGender(), s.getPhotoUrl());
    }
}
