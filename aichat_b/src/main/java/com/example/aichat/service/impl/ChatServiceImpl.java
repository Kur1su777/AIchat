package com.example.aichat.service.impl;

import com.example.aichat.model.ChatMessage;
import com.example.aichat.model.ChatRoom;
import com.example.aichat.model.ChatRoomSummary;
import com.example.aichat.model.Riddle;
import com.example.aichat.service.AiManager;
import com.example.aichat.service.ChatService;
import com.example.aichat.storage.ChatStorage;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ChatServiceImpl implements ChatService {

    private final AiManager aiManager;
    private final ChatStorage storage;

    private final Map<Long, ChatRoom> rooms = new ConcurrentHashMap<>();

    @Override
    public ChatRoom startRoom() {
        long roomId = generateRoomId();
        LocalDateTime now = LocalDateTime.now();
        ChatRoom room = new ChatRoom();
        room.setRoomId(roomId);
        room.setCreatedAt(now);
        room.setUpdatedAt(now);

        storage.getRooms().forEach(rooms::putIfAbsent);
        Set<String> usedQuestions = rooms.values().stream()
                .map(ChatRoom::getQuestion)
                .filter(StringUtils::hasText)
                .collect(Collectors.toSet());

        Riddle riddle = null;
        for (int i = 0; i < 5; i++) {
            Riddle candidate = aiManager.generateRiddle(usedQuestions);
            if (candidate.isAiGenerated()
                    && StringUtils.hasText(candidate.getQuestion())
                    && !usedQuestions.contains(candidate.getQuestion())) {
                riddle = candidate;
                break;
            }
        }
        if (riddle == null || !StringUtils.hasText(riddle.getQuestion())) {
            throw new IllegalStateException("AI 题目生成失败，请稍后重试");
        }

        room.setAnswer(riddle.getAnswer());
        room.setQuestion(riddle.getQuestion());
        room.setAiGenerated(true);
        room.getMessages().add(ChatMessage.builder()
                .role("assistant")
                .content("题目：" + riddle.getQuestion() + "（你可以开始提问，我只会回答“是 / 否 / 与此无关”）")
                .createdAt(now)
                .build());

        rooms.put(roomId, room);
        storage.saveRoom(room);
        return room;
    }

    @Override
    public ChatRoom chat(long roomId, String content) {
        ChatRoom room = getRoomOrThrow(roomId);
        if ("FINISHED".equals(room.getStatus())) {
            return room;
        }
        LocalDateTime now = LocalDateTime.now();
        room.getMessages().add(ChatMessage.builder()
                .role("user")
                .content(content)
                .createdAt(now)
                .build());
        room.setUpdatedAt(now);

        if (shouldEnd(content, room)) {
            return finishRoom(room);
        }

        if (isCorrectGuess(content, room.getAnswer())) {
            String ending = "是的，你答对了！游戏结束，答案是：" + room.getAnswer();
            room.getMessages().add(ChatMessage.builder()
                    .role("assistant")
                    .content(ending)
                    .createdAt(LocalDateTime.now())
                    .build());
            room.setStatus("FINISHED");
            room.setUpdatedAt(LocalDateTime.now());
            storage.saveRoom(room);
            return room;
        }

        String answer = aiManager.doChat(room.getMessages(), room.getQuestion(), room.getAnswer());
        room.getMessages().add(ChatMessage.builder()
                .role("assistant")
                .content(answer)
                .createdAt(LocalDateTime.now())
                .build());
        room.setUpdatedAt(LocalDateTime.now());
        storage.saveRoom(room);

        if (isGameEndedByAi(answer)) {
            room.setStatus("FINISHED");
            storage.saveRoom(room);
        }
        return room;
    }

    @Override
    public ChatRoom end(long roomId) {
        ChatRoom room = getRoomOrThrow(roomId);
        if ("FINISHED".equals(room.getStatus())) {
            return room;
        }
        return finishRoom(room);
    }

    @Override
    public ChatRoom find(long roomId) {
        return getRoomOrThrow(roomId);
    }

    @Override
    public List<ChatRoomSummary> list() {
        storage.getRooms().forEach(rooms::putIfAbsent);
        return rooms.values().stream()
                .sorted(Comparator.comparing(ChatRoom::getUpdatedAt, Comparator.nullsLast(LocalDateTime::compareTo)).reversed())
                .map(room -> ChatRoomSummary.builder()
                        .roomId(room.getRoomId())
                        .lastMessage(room.getMessages().isEmpty() ? null : room.getMessages().get(room.getMessages().size() - 1).getContent())
                        .updatedAt(room.getUpdatedAt())
                        .build())
                .collect(Collectors.toList());
    }

    private ChatRoom finishRoom(ChatRoom room) {
        String ending = "游戏结束，感谢参与。";
        if (StringUtils.hasText(room.getAnswer())) {
            ending = "游戏结束，答案是：" + room.getAnswer();
        }
        room.getMessages().add(ChatMessage.builder()
                .role("assistant")
                .content(ending)
                .createdAt(LocalDateTime.now())
                .build());
        room.setStatus("FINISHED");
        room.setUpdatedAt(LocalDateTime.now());
        storage.saveRoom(room);
        return room;
    }

    private boolean shouldEnd(String content, ChatRoom room) {
        String normalized = content == null ? "" : content.trim();
        long questionCount = room.getMessages().stream()
                .filter(m -> "user".equalsIgnoreCase(m.getRole()))
                .count();
        if (questionCount >= 10) {
            return true;
        }
        return normalized.contains("结束") || normalized.contains("答案") || normalized.contains("放弃") || normalized.contains("退出");
    }

    private boolean isCorrectGuess(String content, String answer) {
        if (!StringUtils.hasText(content) || !StringUtils.hasText(answer)) {
            return false;
        }
        String normUser = normalize(content);
        String normAns = normalize(answer);
        return normUser.contains(normAns) || normAns.contains(normUser);
    }

    private String normalize(String text) {
        return text.replaceAll("[\\p{Punct}\\s]", "").toLowerCase(Locale.ROOT);
    }

    private boolean isGameEndedByAi(String answer) {
        if (!StringUtils.hasText(answer)) {
            return false;
        }
        return answer.contains("游戏结束") || answer.toLowerCase().contains("game over");
    }

    private ChatRoom getRoomOrThrow(long roomId) {
        ChatRoom room = rooms.get(roomId);
        if (room == null) {
            room = storage.getRooms().get(roomId);
            if (room != null) {
                rooms.put(roomId, room);
            }
        }
        if (room == null) {
            throw new IllegalArgumentException("房间不存在或已过期");
        }
        return room;
    }

    private long generateRoomId() {
        long id;
        do {
            id = ThreadLocalRandom.current().nextLong(100000, 999999);
        } while (rooms.containsKey(id));
        return id;
    }
}
