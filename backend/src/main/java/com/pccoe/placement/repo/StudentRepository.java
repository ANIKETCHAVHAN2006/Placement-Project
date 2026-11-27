package com.pccoe.placement.repo;

import com.pccoe.placement.model.Student;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface StudentRepository extends JpaRepository<Student, Long> {
    java.util.List<Student> findByImportBatchId(Long importBatchId);
    Optional<Student> findByPrnIgnoreCase(String prn);
    List<Student> findByDepartmentIgnoreCase(String department);
    Optional<Student> findByCollegeEmailIgnoreCase(String collegeEmail);

    @Query("select s from Student s where lower(s.name) like lower(concat('%', :q, '%')) " +
           "or lower(s.prn) like lower(concat('%', :q, '%')) or lower(s.email) like lower(concat('%', :q, '%'))")
    List<Student> search(String q);
}
