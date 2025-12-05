package com.example.aichat.service;

import com.example.aichat.model.ChatRoom;
import com.example.aichat.model.ChatRoomSummary;

import java.util.List;

public interface ChatService {

    ChatRoom startRoom();

    ChatRoom chat(long roomId, String content);

    ChatRoom end(long roomId);

    ChatRoom find(long roomId);

    List<ChatRoomSummary> list();
}
