package com.example.aichat.service;

import com.example.aichat.model.ChatMessage;
import com.example.aichat.model.Riddle;
import com.volcengine.ark.runtime.model.completion.chat.ChatCompletionRequest;
import com.volcengine.ark.runtime.model.completion.chat.ChatCompletionResult;
import com.volcengine.ark.runtime.model.completion.chat.ChatMessageRole;
import com.volcengine.ark.runtime.service.ArkService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AiManager {

    private static final String MODEL = "deepseek-v3-250324";

    @Autowired(required = false)
    private ArkService arkService;

    /**
     * 生成题目：仅接受模型返回的 JSON question/answer。
     */
    public Riddle generateRiddle() {
        return generateRiddle(Collections.emptySet());
    }

    public Riddle generateRiddle(Set<String> avoidQuestions) {
        if (arkService == null) {
            return Riddle.builder().aiGenerated(false).build();
        }
        StringBuilder avoidPart = new StringBuilder();
        if (avoidQuestions != null && !avoidQuestions.isEmpty()) {
            avoidPart.append("请不要与以下题目重复：");
            int count = 0;
            for (String q : avoidQuestions) {
                if (count >= 5) break;
                avoidPart.append(q).append("；");
                count++;
            }
        }
        String ask = "你是一位脑筋急转弯游戏主持人。当我说“开始”时，请给出一道脑筋急转弯。要求：题干简短、有反转，需要逻辑推理；答案不超过80字；只输出一段纯 JSON，不要其他字符，不要代码块，不要解释。JSON 字段：question，answer。示例：{\\\"question\\\":\\\"...\\\",\\\"answer\\\":\\\"...\\\"}。"
                + avoidPart;
        try {
            ChatCompletionRequest request = ChatCompletionRequest.builder()
                    .model(MODEL)
                    .messages(Arrays.asList(
                            com.volcengine.ark.runtime.model.completion.chat.ChatMessage.builder()
                                    .role(ChatMessageRole.USER)
                                    .content(ask)
                                    .build()
                    ))
                    .build();
            ChatCompletionResult result = arkService.createChatCompletion(request);
            String content = (result.getChoices() == null || result.getChoices().isEmpty())
                    ? null
                    : String.valueOf(result.getChoices().get(0).getMessage().getContent());
            Riddle parsed = tryParseRiddle(content);
            if (parsed != null) {
                parsed.setAiGenerated(true);
                return parsed;
            }
        } catch (Exception ignore) {
            // fallback below
        }
        return Riddle.builder().aiGenerated(false).build();
    }

    /**
     * 裁判：强制三选一，结束条件输出答案。
     */
    public String doChat(List<ChatMessage> messages, String question, String answer) {
        String fallback = buildFallback(messages);
        if (arkService == null) {
            return sanitizeYesNo(fallback);
        }
        try {
            String systemPrompt = "你是一位脑筋急转弯游戏主持人。题目是：" + question +
                    "。谜底是：" + answer +
                    "。严格按以下规则回答：\n" +
                    "1) 我问问题时，只能输出以下之一：是 / 否 / 与此无关。不得复述、不得解释、不得输出其他内容。\n" +
                    "2) 若我说“不想玩了/告诉我答案/揭晓答案/退出”，或已经问了10个问题仍无头绪，或我已接近真相，请结束游戏，直接输出“游戏结束。答案：" + answer + "”，可附一句简短点评。\n" +
                    "3) 未满足结束条件时，任何回答都必须是“是 / 否 / 与此无关”。";

            List<com.volcengine.ark.runtime.model.completion.chat.ChatMessage> arkMessages = messages.stream()
                    .map(this::toArkMessage)
                    .collect(Collectors.toList());
            arkMessages.add(0, com.volcengine.ark.runtime.model.completion.chat.ChatMessage.builder()
                    .role(ChatMessageRole.SYSTEM)
                    .content(systemPrompt)
                    .build());

            ChatCompletionRequest request = ChatCompletionRequest.builder()
                    .model(MODEL)
                    .messages(arkMessages)
                    .build();
            ChatCompletionResult result = arkService.createChatCompletion(request);
            if (result.getChoices() == null || result.getChoices().isEmpty()) {
                return sanitizeYesNo(fallback);
            }
            Object content = result.getChoices().get(0).getMessage().getContent();
            return sanitizeYesNo(content == null ? fallback : content.toString());
        } catch (Exception ex) {
            return sanitizeYesNo(fallback);
        }
    }

    private com.volcengine.ark.runtime.model.completion.chat.ChatMessage toArkMessage(ChatMessage message) {
        ChatMessageRole role = ChatMessageRole.USER;
        if ("assistant".equalsIgnoreCase(message.getRole())) {
            role = ChatMessageRole.ASSISTANT;
        } else if ("system".equalsIgnoreCase(message.getRole())) {
            role = ChatMessageRole.SYSTEM;
        }
        return com.volcengine.ark.runtime.model.completion.chat.ChatMessage.builder()
                .role(role)
                .content(message.getContent())
                .build();
    }

    private String buildFallback(List<ChatMessage> messages) {
        String lastUserText = messages.stream()
                .filter(m -> "user".equalsIgnoreCase(m.getRole()))
                .reduce((first, second) -> second)
                .map(ChatMessage::getContent)
                .orElse("")
                .toLowerCase(Locale.ROOT);

        if (!StringUtils.hasText(lastUserText)) {
            return "与此无关";
        }
        if (lastUserText.contains("是否") || lastUserText.contains("吗") || lastUserText.contains("是不是")) {
            return pickStrict();
        }
        if (lastUserText.contains("答案") || lastUserText.contains("结束") || lastUserText.contains("放弃")) {
            return "与此无关";
        }
        if (lastUserText.length() < 4) {
            return "与此无关";
        }
        return pickStrict();
    }

    private String pickStrict() {
        List<String> options = Arrays.asList("是", "否", "与此无关");
        return options.get(ThreadLocalRandom.current().nextInt(options.size()));
    }

    private String sanitizeYesNo(String answer) {
        if (!StringUtils.hasText(answer)) {
            return "与此无关";
        }
        String text = answer.trim();
        if ("是".equals(text) || "否".equals(text) || "与此无关".equals(text)) {
            return text;
        }
        if (text.contains("不是") || text.contains("否")) {
            return "否";
        }
        if (text.startsWith("是") || text.contains("是")) {
            return "是";
        }
        return "与此无关";
    }

    private Riddle tryParseRiddle(String content) {
        if (!StringUtils.hasText(content)) {
            return null;
        }
        String cleaned = content.trim()
                .replaceAll("(?is)^```json\\s*", "")
                .replaceAll("(?is)^```\\s*", "")
                .replaceAll("(?is)```$", "")
                .trim();
        String question = regexExtract(cleaned, "\"question\"\\s*[:：]\\s*\"(.*?)\"");
        String answer = regexExtract(cleaned, "\"answer\"\\s*[:：]\\s*\"(.*?)\"");
        if (!StringUtils.hasText(question) || !StringUtils.hasText(answer)) {
            question = regexExtract(cleaned, "question\\s*[:：]\\s*\"?(.*?)\"?(,|})");
            answer = regexExtract(cleaned, "answer\\s*[:：]\\s*\"?(.*?)\"?(,|})");
        }
        if (StringUtils.hasText(question) && StringUtils.hasText(answer)) {
            return Riddle.builder().question(question).answer(answer).aiGenerated(true).build();
        }
        return null;
    }

    private String regexExtract(String text, String pattern) {
        Matcher m = Pattern.compile(pattern, Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(text);
        if (m.find()) {
            return m.group(1).trim();
        }
        return null;
    }

    /** 调试用：是否已创建 ArkService */
    public boolean isArkEnabled() {
        return arkService != null;
    }
}
