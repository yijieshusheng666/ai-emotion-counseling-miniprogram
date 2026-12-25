package com.aimindcare.service;

import com.aimindcare.common.TimeUtil;
import com.aimindcare.entity.Account;
import com.aimindcare.entity.Notification;
import com.aimindcare.repository.AccountRepository;
import com.aimindcare.repository.NotificationRepository;
import com.aimindcare.security.Principal;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class NotificationService {
    public static final String USER = "USER";
    public static final String ACCOUNT = "ACCOUNT";

    private final NotificationRepository repository;
    private final AccountRepository accountRepository;

    public NotificationService(NotificationRepository repository, AccountRepository accountRepository) {
        this.repository = repository;
        this.accountRepository = accountRepository;
    }

    public void notifyUser(Long userId, String type, String title, String content,
                           String relatedType, Long relatedId) {
        if (userId == null) {
            return;
        }
        create(USER, userId, type, title, content, relatedType, relatedId);
    }

    public void notifyAccount(Long accountId, String type, String title, String content,
                              String relatedType, Long relatedId) {
        if (accountId == null) {
            return;
        }
        create(ACCOUNT, accountId, type, title, content, relatedType, relatedId);
    }

    public void notifyCounselor(Long counselorId, String type, String title, String content,
                                String relatedType, Long relatedId) {
        if (counselorId == null) {
            return;
        }
        Optional<Account> account = accountRepository.findFirstByCounselorIdAndRole(counselorId, "COUNSELOR");
        account.ifPresent(a -> notifyAccount(a.getId(), type, title, content, relatedType, relatedId));
    }

    public void notifyRole(String role, String type, String title, String content,
                           String relatedType, Long relatedId) {
        for (Account account : accountRepository.findByRoleAndStatus(role, "ACTIVE")) {
            notifyAccount(account.getId(), type, title, content, relatedType, relatedId);
        }
    }

    private void create(String recipientType, Long recipientId, String type, String title, String content,
                        String relatedType, Long relatedId) {
        if (repository.existsByRecipientTypeAndRecipientIdAndTypeAndRelatedTypeAndRelatedId(
                recipientType, recipientId, type, relatedType, relatedId)) {
            return;
        }
        Notification n = new Notification();
        n.setRecipientType(recipientType);
        n.setRecipientId(recipientId);
        n.setType(type);
        n.setTitle(title);
        n.setContent(content);
        n.setRelatedType(relatedType);
        n.setRelatedId(relatedId);
        n.setReadFlag(false);
        n.setCreatedAt(TimeUtil.now());
        repository.save(n);
    }

    public List<Notification> list(Principal principal) {
        if (principal == null) {
            return List.of();
        }
        if (principal.isUser()) {
            if (principal.userId() == null) {
                return List.of();
            }
            return repository.findByRecipientTypeAndRecipientIdOrderByCreatedAtDesc(USER, principal.userId());
        }
        return repository.findByRecipientTypeAndRecipientIdOrderByCreatedAtDesc(ACCOUNT, principal.accountId());
    }

    public long unreadCount(Principal principal) {
        if (principal == null) {
            return 0;
        }
        if (principal.isUser()) {
            return principal.userId() == null ? 0
                    : repository.countByRecipientTypeAndRecipientIdAndReadFlagFalse(USER, principal.userId());
        }
        return repository.countByRecipientTypeAndRecipientIdAndReadFlagFalse(ACCOUNT, principal.accountId());
    }

    public void markRead(Principal principal, Long notificationId) {
        Notification n = repository.findById(notificationId).orElse(null);
        if (n == null) {
            return;
        }
        boolean mine;
        if (principal.isUser()) {
            mine = USER.equals(n.getRecipientType()) && principal.userId() != null
                    && n.getRecipientId().equals(principal.userId());
        } else {
            mine = ACCOUNT.equals(n.getRecipientType()) && n.getRecipientId().equals(principal.accountId());
        }
        if (!mine) {
            return;
        }
        n.setReadFlag(true);
        repository.save(n);
    }

    public void markAllRead(Principal principal) {
        for (Notification n : list(principal)) {
            if (!n.isReadFlag()) {
                n.setReadFlag(true);
                repository.save(n);
            }
        }
    }
}
