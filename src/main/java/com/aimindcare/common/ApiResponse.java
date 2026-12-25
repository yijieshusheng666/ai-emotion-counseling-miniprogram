package com.aimindcare.common;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 统一返回结构：{ code, message, data }。
 * code = 0 表示成功；非 0 时与 HTTP 状态码保持一致。
 */
public record ApiResponse<T>(int code, String message, T data) {

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(0, "ok", data);
    }

    public static ApiResponse<Void> ok() {
        return new ApiResponse<>(0, "ok", null);
    }

    public static <T> ApiResponse<T> error(int code, String message) {
        return new ApiResponse<>(code, message, null);
    }

    /** 便于构造可含 null 值的视图对象。 */
    public static class View extends LinkedHashMap<String, Object> {
        public static View of(Object... kv) {
            View v = new View();
            for (int i = 0; i + 1 < kv.length; i += 2) {
                v.put(String.valueOf(kv[i]), kv[i + 1]);
            }
            return v;
        }

        @Override
        public View put(String key, Object value) {
            super.put(key, value);
            return this;
        }

        public View with(String key, Object value) {
            super.put(key, value);
            return this;
        }
    }

    public static View view(Object... kv) {
        return View.of(kv);
    }

    public static Map<String, Object> map(Object... kv) {
        return View.of(kv);
    }
}
