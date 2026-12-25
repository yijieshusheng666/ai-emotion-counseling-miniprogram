package com.aimindcare.service;

import com.aimindcare.common.BusinessException;
import com.aimindcare.entity.Account;
import com.aimindcare.entity.AnonSession;
import com.aimindcare.entity.Organization;
import com.aimindcare.entity.RiskEvent;
import com.aimindcare.entity.User;
import com.aimindcare.repository.AccountRepository;
import com.aimindcare.repository.AnonSessionRepository;
import com.aimindcare.repository.OrganizationRepository;
import com.aimindcare.repository.RiskEventRepository;
import com.aimindcare.repository.UserRepository;
import com.aimindcare.security.PasswordHasher;
import com.aimindcare.security.Principal;
import com.aimindcare.security.Role;
import com.aimindcare.security.TokenService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class AuthService {
    private final AccountRepository accountRepository;
    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final AnonSessionRepository sessionRepository;
    private final RiskEventRepository riskEventRepository;
    private final TokenService tokenService;
    private final EncryptionService encryptionService;
    private final AuditService auditService;
    private final WeChatService weChatService;

    public AuthService(AccountRepository accountRepository, UserRepository userRepository,
                       OrganizationRepository organizationRepository, AnonSessionRepository sessionRepository,
                       RiskEventRepository riskEventRepository,
                       TokenService tokenService, EncryptionService encryptionService, AuditService auditService,
                       WeChatService weChatService) {
        this.accountRepository = accountRepository;
        this.userRepository = userRepository;
        this.organizationRepository = organizationRepository;
        this.sessionRepository = sessionRepository;
        this.riskEventRepository = riskEventRepository;
        this.tokenService = tokenService;
        this.encryptionService = encryptionService;
        this.auditService = auditService;
        this.weChatService = weChatService;
    }

    public TokenResult login(String username, String password) {
        Account account = accountRepository.findByUsername(username == null ? "" : username.trim()).orElse(null);
        if (account == null || !"ACTIVE".equals(account.getStatus())
                || !PasswordHasher.verify(password == null ? "" : password, account.getPasswordHash())) {
            auditService.logAs(null, null, username, "LOGIN_FAILED", "account", username, "用户名或密码错误");
            throw BusinessException.unauthorized("账号或密码不正确");
        }
        Role role;
        try {
            role = Role.valueOf(account.getRole());
        } catch (Exception e) {
            throw BusinessException.forbidden("账号角色配置异常");
        }
        Principal template = new Principal(null, role, null, null, account.getId(),
                account.getCounselorId(), account.getOrgId(), account.getDisplayName(), account.getUsername());
        String token = tokenService.issue(template);
        auditService.logAs(role.name(), account.getId(), account.getDisplayName(),
                "LOGIN_SUCCESS", "account", account.getId(), null);
        return new TokenResult(token, tokenService.resolve(token));
    }

    public TokenResult anonymous(String deviceKey) {
        validateDeviceKey(deviceKey);
        String openid = "web:" + EncryptionService.sha256Hex(deviceKey);
        Optional<User> user = userRepository.findByOpenid(openid);
        Principal template = new Principal(null, Role.USER, deviceKey,
                user.map(User::getId).orElse(null), null, null,
                user.map(User::getOrgId).orElse(null),
                user.map(User::getNickname).orElse("匿名来访者"), null);
        String token = tokenService.issue(template);
        return new TokenResult(token, tokenService.resolve(token));
    }

    /**
     * 微信小程序静默登录：code 换 openid，优先复用同一设备已绑定的本地账号，
     * 避免用户首次微信登录时丢掉此前的匿名对话与预约。
     */
    @Transactional
    public TokenResult wechatLogin(String code, String deviceKey) {
        validateDeviceKey(deviceKey);
        String wechatOpenid = "wx:" + weChatService.exchangeOpenid(code);
        User user = userRepository.findByOpenid(wechatOpenid).orElse(null);
        if (user == null) {
            String localOpenid = "web:" + EncryptionService.sha256Hex(deviceKey);
            User local = userRepository.findByOpenid(localOpenid).orElse(null);
            if (local != null && !"DELETED".equals(local.getStatus())) {
                user = local;
                user.setOpenid(wechatOpenid);
            } else {
                user = new User();
                user.setOpenid(wechatOpenid);
                user.setNickname("微信用户");
                user.setStatus("ACTIVE");
                List<Organization> orgs = organizationRepository.findAllByOrderByIdAsc();
                user.setOrgId(orgs.isEmpty() ? null : orgs.get(0).getId());
            }
        }
        if (user.getNickname() == null || user.getNickname().isBlank()) {
            user.setNickname("微信用户");
        }
        user = userRepository.save(user);
        linkCurrentSession(user.getId(), deviceKey);

        Principal template = new Principal(null, Role.USER, deviceKey, user.getId(), null, null,
                user.getOrgId(), user.getNickname(), null);
        String token = tokenService.issue(template);
        auditService.logAs(Role.USER.name(), user.getId(), user.getNickname(),
                "WECHAT_LOGIN", "user", user.getId(), "微信小程序登录");
        return new TokenResult(token, tokenService.resolve(token));
    }

    @Transactional
    public TokenResult bind(Principal principal, String nickname, String realName, String phone,
                            boolean linkSession) {
        if (principal == null || principal.deviceKey() == null) {
            throw BusinessException.forbidden("请以用户身份建立匿名会话");
        }
        validateDeviceKey(principal.deviceKey());
        if (phone != null && !phone.isBlank() && !phone.matches("^1\\d{10}$")) {
            throw BusinessException.badRequest("手机号格式不正确");
        }
        if (realName != null && realName.length() > 30) {
            throw BusinessException.badRequest("姓名长度不能超过 30 个字符");
        }
        if (nickname != null && nickname.length() > 30) {
            throw BusinessException.badRequest("昵称长度不能超过 30 个字符");
        }
        User user;
        if (principal.userId() != null) {
            user = userRepository.findById(principal.userId())
                    .orElseThrow(() -> BusinessException.notFound("用户不存在"));
        } else {
            String openid = "web:" + EncryptionService.sha256Hex(principal.deviceKey());
            user = userRepository.findByOpenid(openid).orElseGet(User::new);
            if (user.getId() == null) {
                user.setOpenid(openid);
                List<Organization> orgs = organizationRepository.findAllByOrderByIdAsc();
                user.setOrgId(orgs.isEmpty() ? null : orgs.get(0).getId());
            }
        }
        user.setNickname(nickname == null || nickname.isBlank() ? "来访者" : nickname.trim());
        if (realName != null && !realName.isBlank()) {
            user.setRealNameEnc(encryptionService.encrypt(realName.trim()));
        }
        if (phone != null && !phone.isBlank()) {
            user.setPhoneEnc(encryptionService.encrypt(phone.trim()));
        }
        user.setStatus("ACTIVE");
        user = userRepository.save(user);

        if (linkSession) {
            linkCurrentSession(user.getId(), principal.deviceKey());
        }

        String token = tokenService.reissueForUser(principal.token(), user.getId(), user.getOrgId(),
                user.getNickname());
        auditService.logAs(Role.USER.name(), user.getId(), user.getNickname(),
                "IDENTITY_BIND", "user", user.getId(), linkSession ? "已关联本次匿名会话" : "未关联匿名会话");
        return new TokenResult(token, tokenService.resolve(token));
    }

    public User requireUser(Principal principal) {
        if (principal == null || !principal.isUser() || principal.userId() == null) {
            throw BusinessException.forbidden("请先完成身份绑定后再使用该功能");
        }
        return userRepository.findById(principal.userId())
                .orElseThrow(() -> BusinessException.notFound("用户不存在"));
    }

    public void logout(String token) {
        tokenService.revoke(token);
    }

    private void linkCurrentSession(Long userId, String deviceKey) {
        List<AnonSession> sessions = sessionRepository
                .findByDeviceKeyAndClearedFalseOrderByStartedAtDesc(deviceKey);
        if (sessions.isEmpty()) {
            return;
        }
        AnonSession current = sessions.get(0);
        if (userId.equals(current.getUserId())) {
            return;
        }
        current.setUserId(userId);
        sessionRepository.save(current);
        for (RiskEvent event : riskEventRepository.findBySessionIdOrderByCreatedAtDesc(current.getId())) {
            event.setUserId(userId);
            riskEventRepository.save(event);
        }
    }

    private void validateDeviceKey(String deviceKey) {
        if (deviceKey == null || deviceKey.length() < 8 || deviceKey.length() > 128
                || !deviceKey.matches("^[A-Za-z0-9\\-_]+$")) {
            throw BusinessException.badRequest("设备标识格式不正确");
        }
    }

    public record TokenResult(String token, Principal principal) {
    }
}
