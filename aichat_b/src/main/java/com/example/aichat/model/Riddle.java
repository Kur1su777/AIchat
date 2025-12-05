package com.example.aichat.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class Riddle {
    private String question;
    private String answer;
    /**
     * 是否由大模型生成
     */
    private boolean aiGenerated;
}
