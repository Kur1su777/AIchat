package com.example.aichat.controller;

import com.example.aichat.model.Riddle;
import com.example.aichat.service.AiManager;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * 简单的 AI 调用自检接口，便于排查 500。
 */
@RestController
@RequestMapping("/debug")
@RequiredArgsConstructor
public class DebugController {

    private final AiManager aiManager;

    @GetMapping("/ping")
    public ResponseEntity<Map<String, Object>> ping() {
        Map<String, Object> resp = new HashMap<>();
        try {
            Riddle riddle = aiManager.generateRiddle(Collections.emptySet());
            resp.put("aiGenerated", riddle.isAiGenerated());
            resp.put("question", riddle.getQuestion());
            resp.put("answer", riddle.getAnswer());
            resp.put("arkServicePresent", aiManager.isArkEnabled());
            resp.put("status", "ok");
            return ResponseEntity.ok(resp);
        } catch (Exception ex) {
            resp.put("status", "error");
            resp.put("message", ex.getMessage());
            return ResponseEntity.internalServerError().body(resp);
        }
    }
}
