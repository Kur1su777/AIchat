package com.example.aichat.model;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Data
public class ChatRoom {

    private Long roomId;

    private String question;

    private List<ChatMessage> messages = new ArrayList<>();

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updatedAt;

    /**
     * ACTIVE / FINISHED
     */
    private String status = "ACTIVE";

    @JsonIgnore
    private String answer;

    /**
     * 题目是否由大模型生成（true 为模型生成，false 为本地题库）
     */
    private boolean aiGenerated;
}
