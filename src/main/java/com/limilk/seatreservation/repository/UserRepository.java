package com.limilk.seatreservation.repository;

import com.limilk.seatreservation.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByStudentNo(String studentNo);

    boolean existsByStudentNo(String studentNo);

    List<User> findByCreditLessThanOrderByCreditAsc(Integer credit);

    long countByRole(String role);

    List<User> findAllByOrderByStudentNoAsc();
}
