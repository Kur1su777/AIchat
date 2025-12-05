package com.example.aichat.storage;

import com.example.aichat.model.ChatRoom;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import lombok.SneakyThrows;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

/**
 * 简单本地文件持久化，防止历史对话重启丢失。
 */
@Component
public class ChatStorage {

    private final Map<Long, ChatRoom> roomStore = new HashMap<>();
    private final ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
    private final Path storePath = Path.of("data", "chat_history.json");

    @PostConstruct
    public void init() {
        load();
    }

    public synchronized Map<Long, ChatRoom> getRooms() {
        return roomStore;
    }

    public synchronized void saveRoom(ChatRoom room) {
        roomStore.put(room.getRoomId(), room);
        persist();
    }

    public synchronized void removeRoom(long roomId) {
        roomStore.remove(roomId);
        persist();
    }

    @SneakyThrows
    private void load() {
        File file = storePath.toFile();
        if (!file.exists()) {
            Files.createDirectories(storePath.getParent());
            return;
        }
        try {
            byte[] bytes = Files.readAllBytes(storePath);
            if (bytes.length == 0) {
                return;
            }
            Map<Long, ChatRoom> loaded = mapper.readValue(bytes, mapper.getTypeFactory()
                    .constructMapType(Map.class, Long.class, ChatRoom.class));
            roomStore.clear();
            roomStore.putAll(loaded);
        } catch (Exception ex) {
            // 旧数据解析失败，备份并清空
            String backupName = "chat_history_" + DateTimeFormatter.ofPattern("yyyyMMddHHmmss").format(java.time.LocalDateTime.now()) + ".bad";
            Files.createDirectories(storePath.getParent());
            Files.move(storePath, storePath.getParent().resolve(backupName));
        }
    }

    @SneakyThrows
    private void persist() {
        Files.createDirectories(storePath.getParent());
        mapper.writerWithDefaultPrettyPrinter().writeValue(storePath.toFile(), roomStore);
    }
}
