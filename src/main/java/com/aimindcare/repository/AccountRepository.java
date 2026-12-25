package com.aimindcare.repository;

import com.aimindcare.entity.Account;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AccountRepository extends JpaRepository<Account, Long> {
    Optional<Account> findByUsername(String username);

    List<Account> findAllByOrderByIdAsc();

    List<Account> findByRoleAndStatus(String role, String status);

    Optional<Account> findFirstByCounselorIdAndRole(Long counselorId, String role);
}
