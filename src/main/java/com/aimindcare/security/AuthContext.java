package com.aimindcare.security;

import com.aimindcare.common.BusinessException;

import java.util.Arrays;

public final class AuthContext {
    private static final ThreadLocal<Principal> HOLDER = new ThreadLocal<>();

    private AuthContext() {
    }

    public static void set(Principal principal) {
        HOLDER.set(principal);
    }

    public static Principal get() {
        Principal p = HOLDER.get();
        if (p == null) {
            throw BusinessException.unauthorized("请先建立会话或登录");
        }
        return p;
    }

    public static Principal peek() {
        return HOLDER.get();
    }

    public static void clear() {
        HOLDER.remove();
    }

    public static void require(Role... roles) {
        Principal p = get();
        if (!Arrays.asList(roles).contains(p.role())) {
            throw BusinessException.forbidden("当前角色无权执行该操作");
        }
    }

    public static void requireStaff() {
        if (!get().isStaff()) {
            throw BusinessException.forbidden("该操作仅对工作人员开放");
        }
    }
}
