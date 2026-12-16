package com.seathold.user.controller;

import com.seathold.common.BusinessException;
import com.seathold.common.ErrorCode;
import com.seathold.common.Result;
import com.seathold.user.service.RuleAssistant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/** Small authenticated SeatHold helper powered by Alibaba Cloud Model Studio's Qwen API. */
@RestController
@RequestMapping("/api/assistant")
public class AssistantController {
    private static final int MAX_MESSAGES = 8;
    private static final int MAX_MESSAGE_LENGTH = 1200;

    private final JdbcTemplate db;
    private final String apiKey;
    private final String baseUrl;
    private final String model;
    private final RestTemplate http;
    private final RuleAssistant rules;
    private final AtomicLong qwenUnavailableUntil = new AtomicLong();

    public AssistantController(JdbcTemplate db,
                               @Value("${seathold.qwen.api-key:}") String apiKey,
                               @Value("${seathold.qwen.base-url}") String baseUrl,
                               @Value("${seathold.qwen.model}") String model,
                               RuleAssistant rules) {
        this.db = db;
        this.apiKey = apiKey;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.model = model;
        this.rules = rules;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(25000);
        this.http = new RestTemplate(factory);
    }

    public record ChatMessage(String role, String content) {}
    public record ChatRequest(List<ChatMessage> messages) {}

    @PostMapping("/chat")
    public Result<Map<String, String>> chat(@RequestHeader("X-User-Id") long userId,
                                           @RequestBody ChatRequest request) {
        List<ChatMessage> history = request == null || request.messages() == null
                ? List.of() : request.messages();
        if (history.isEmpty() || history.size() > MAX_MESSAGES) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "Send between 1 and 8 recent chat messages.");
        }

        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", systemPrompt()));
        for (ChatMessage message : history) {
            if (message == null || message.content() == null
                    || message.content().isBlank() || message.content().length() > MAX_MESSAGE_LENGTH
                    || !("user".equals(message.role()) || "assistant".equals(message.role()))) {
                throw new BusinessException(ErrorCode.INVALID_INPUT, "Chat messages must be short user or assistant text.");
            }
            Map<String, String> item = new LinkedHashMap<>();
            item.put("role", message.role());
            item.put("content", message.content().trim());
            messages.add(item);
        }
        if (!"user".equals(history.get(history.size() - 1).role())) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "The latest chat message must be from you.");
        }

        String question = history.get(history.size() - 1).content().trim();
        if (apiKey == null || apiKey.isBlank() || System.currentTimeMillis() < qwenUnavailableUntil.get()) {
            return Result.ok(answer(rules.reply(userId, question), "RULES"));
        }

        try {
            return Result.ok(answer(askQwen(messages), "QWEN"));
        } catch (RuntimeException ex) {
            // Briefly stop sending requests to an unavailable/badly configured provider.
            qwenUnavailableUntil.set(System.currentTimeMillis() + 60_000);
            return Result.ok(answer(rules.reply(userId, question), "RULES"));
        }
    }

    private Map<String, String> answer(String reply, String mode) {
        return Map.of("reply", reply, "mode", mode);
    }

    private String askQwen(List<Map<String, String>> messages) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", model);
        payload.put("messages", messages);
        payload.put("temperature", 0.4);
        payload.put("max_tokens", 350);

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(apiKey);
        headers.setContentType(MediaType.APPLICATION_JSON);
        Map<?, ?> response = http.postForObject(baseUrl + "/chat/completions",
                new HttpEntity<>(payload, headers), Map.class);
        List<?> choices = response == null ? null : (List<?>) response.get("choices");
        if (choices == null || choices.isEmpty() || !(choices.get(0) instanceof Map<?, ?> choice)) {
            throw new IllegalStateException("Qwen returned an empty response");
        }
        Object message = choice.get("message");
        Object content = message instanceof Map<?, ?> map ? map.get("content") : null;
        if (!(content instanceof String reply) || reply.isBlank()) throw new IllegalStateException("Qwen returned an empty response");
        return reply.trim();
    }

    private String systemPrompt() {
        StringBuilder prompt = new StringBuilder("You are SeatHold's concise ticket-booking helper. "
                + "Answer in plain, friendly language. Help with finding events, choosing seats, "
                + "waitlists, favorites, alerts, bookings, and payment steps. Never claim to book, "
                + "cancel, pay, or change an account for the user. Do not ask for passwords or card details. "
                + "If a question needs account-specific information or an action, direct the user to the relevant SeatHold page. "
                + "Use only the upcoming event facts below for event-specific answers; say when you do not know. "
                + "Keep answers under 100 words.\n\nUpcoming events from SeatHold:\n");
        try {
            List<Map<String, Object>> events = db.queryForList("SELECT name,category,venue,city,start_time,price "
                    + "FROM seathold_event.t_event WHERE status='ON_SALE' AND start_time>NOW() "
                    + "ORDER BY start_time LIMIT 12");
            if (events.isEmpty()) prompt.append("No upcoming events are currently listed.\n");
            for (Map<String, Object> event : events) {
                prompt.append("- ").append(event.get("name"))
                        .append(" | ").append(event.get("category"))
                        .append(" | ").append(event.get("venue"))
                        .append(" | ").append(event.get("city"))
                        .append(" | ").append(event.get("start_time"))
                        .append(" | from $").append(event.get("price")).append('\n');
            }
        } catch (RuntimeException ignored) {
            prompt.append("Event details are temporarily unavailable. Do not invent event details.\n");
        }
        return prompt.toString();
    }
}
