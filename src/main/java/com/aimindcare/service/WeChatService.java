package com.aimindcare.service;

import com.aimindcare.common.BusinessException;
import com.aimindcare.config.AppProperties;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Map;

/**
 * 微信小程序登录：服务端用 code 换取 openid。
 * AppSecret 只从环境变量读取，不下发到客户端。
 */
@Service
public class WeChatService {
    private static final String JS_CODE_URL = "https://api.weixin.qq.com/sns/jscode2session";

    private final AppProperties properties;
    private final RestClient restClient = RestClient.create();

    public WeChatService(AppProperties properties) {
        this.properties = properties;
    }

    public boolean configured() {
        return properties.getWechat().configured();
    }

    public String exchangeOpenid(String code) {
        if (code == null || code.isBlank()) {
            throw BusinessException.badRequest("微信登录 code 不能为空");
        }
        if (!configured()) {
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE,
                    "微信登录尚未配置，请使用匿名会话或联系管理员配置 WECHAT_APP_ID / WECHAT_APP_SECRET");
        }
        String url = UriComponentsBuilder.fromHttpUrl(JS_CODE_URL)
                .queryParam("appid", properties.getWechat().getAppId())
                .queryParam("secret", properties.getWechat().getAppSecret())
                .queryParam("js_code", code)
                .queryParam("grant_type", "authorization_code")
                .build()
                .encode()
                .toUriString();
        Map<?, ?> body;
        try {
            body = restClient.get().uri(url).retrieve().body(Map.class);
        } catch (RestClientException e) {
            throw new BusinessException(HttpStatus.BAD_GATEWAY, "微信登录服务暂时不可用，请稍后再试");
        }
        if (body == null) {
            throw new BusinessException(HttpStatus.BAD_GATEWAY, "微信登录未返回结果");
        }
        Object errcode = body.get("errcode");
        Object openid = body.get("openid");
        if (errcode != null && !"0".equals(String.valueOf(errcode))) {
            throw BusinessException.unauthorized("微信登录失败，请重新打开小程序");
        }
        if (openid == null || String.valueOf(openid).isBlank()) {
            throw BusinessException.unauthorized("微信登录未返回 openid");
        }
        return String.valueOf(openid);
    }
}
