package com.aimindcare.repository;

import com.aimindcare.entity.Message;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface MessageRepository extends JpaRepository<Message, Long> {
    List<Message> findBySessionIdOrderByCreatedAtAscIdAsc(Long sessionId);

    List<Message> findTop12BySessionIdOrderByCreatedAtDescIdDesc(Long sessionId);

    List<Message> findBySessionIdInOrderByCreatedAtDescIdDesc(Collection<Long> sessionIds);

    long countBySessionIdAndRole(Long sessionId, String role);

    long countBySessionId(Long sessionId);

    long countBySessionIdIn(Collection<Long> sessionIds);

    void deleteBySessionIdIn(Collection<Long> sessionIds);
}
