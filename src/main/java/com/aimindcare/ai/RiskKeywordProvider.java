package com.aimindcare.ai;

import com.aimindcare.config.AppProperties;
import com.aimindcare.entity.RiskKeyword;
import com.aimindcare.repository.RiskKeywordRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 安全兜底层：高危/中危关键词从数据库读取，管理员维护后即时生效；
 * 数据库为空时回落到配置文件，保证规则通道始终可用且独立于模型。
 */
@Service
public class RiskKeywordProvider {
    private final RiskKeywordRepository repository;
    private final AppProperties properties;

    public RiskKeywordProvider(RiskKeywordRepository repository, AppProperties properties) {
        this.repository = repository;
        this.properties = properties;
    }

    public List<String> highKeywords() {
        List<String> fromDb = keywords("HIGH");
        return fromDb.isEmpty() ? sorted(properties.getRisk().getHighKeywords()) : fromDb;
    }

    public List<String> mediumKeywords() {
        List<String> fromDb = keywords("MEDIUM");
        return fromDb.isEmpty() ? sorted(properties.getRisk().getMediumKeywords()) : fromDb;
    }

    private List<String> keywords(String level) {
        List<String> values = new ArrayList<>();
        for (RiskKeyword keyword : repository.findByEnabledTrue()) {
            if (level.equals(keyword.getLevel()) && keyword.getKeyword() != null && !keyword.getKeyword().isBlank()) {
                values.add(keyword.getKeyword().trim());
            }
        }
        return sorted(values);
    }

    private List<String> sorted(List<String> values) {
        List<String> result = new ArrayList<>(values);
        result.sort(Comparator.comparingInt(String::length).reversed());
        return result;
    }
}
