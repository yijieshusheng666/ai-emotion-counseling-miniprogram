package com.aimindcare.service;

import com.aimindcare.common.ApiResponse.View;
import com.aimindcare.config.AppProperties;
import com.aimindcare.entity.ContentTemplate;
import com.aimindcare.repository.ContentTemplateRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class TopicService {
    private final ContentTemplateRepository repository;
    private final AppProperties properties;

    public TopicService(ContentTemplateRepository repository, AppProperties properties) {
        this.repository = repository;
        this.properties = properties;
    }

    public List<View> list() {
        List<View> views = new ArrayList<>();
        List<ContentTemplate> templates = repository.findByTypeAndStatusOrderByCodeAsc("TOPIC", "APPROVED");
        if (!templates.isEmpty()) {
            for (ContentTemplate template : templates) {
                String content = template.getContent();
                int index = content.indexOf('|');
                String title = index >= 0 ? content.substring(0, index) : content;
                String prompt = index >= 0 ? content.substring(index + 1) : content;
                views.add(View.of("code", template.getCode(), "title", title, "prompt", prompt));
            }
            return views;
        }
        for (AppProperties.Topic topic : properties.getTopics()) {
            views.add(View.of("code", null, "title", topic.getTitle(), "prompt", topic.getPrompt()));
        }
        return views;
    }
}
