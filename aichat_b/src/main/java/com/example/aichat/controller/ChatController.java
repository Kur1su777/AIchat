package com.example.aichat.controller;

import com.example.aichat.model.ChatRoom;
import com.example.aichat.model.ChatRoomSummary;
import com.example.aichat.service.ChatService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/rooms")
@CrossOrigin
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chatService;

    /**
     * 开始新的一局，返回房间和首条题目
     */
    @PostMapping
    public ChatRoom startRoom() {
        return chatService.startRoom();
    }

    /**
     * 历史房间列表
     */
    @GetMapping
    public List<ChatRoomSummary> listRooms() {
        return chatService.list();
    }

    /**
     * 获取单个房间详情
     */
    @GetMapping("/{roomId}")
    public ChatRoom getRoom(@PathVariable long roomId) {
        return chatService.find(roomId);
    }

    /**
     * 发送聊天内容
     */
    @PostMapping("/{roomId}/chat")
    public ChatRoom chat(@PathVariable long roomId, @RequestBody ChatRequest request) {
        return chatService.chat(roomId, request.getContent());
    }

    /**
     * 主动结束
     */
    @PostMapping("/{roomId}/end")
    public ChatRoom end(@PathVariable long roomId) {
        return chatService.end(roomId);
    }

    @Data
    public static class ChatRequest {
        private String content;
    }
}
