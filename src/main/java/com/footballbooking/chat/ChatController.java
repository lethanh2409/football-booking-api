package com.footballbooking.chat;

import com.footballbooking.auth.AuthUser;
import com.footballbooking.chat.ChatDtos.ChatRequest;
import com.footballbooking.chat.ChatDtos.ChatResponse;
import com.footballbooking.chat.ChatDtos.ConversationResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chatService;

    @PostMapping
    public ChatResponse chat(@Valid @RequestBody ChatRequest request, @AuthenticationPrincipal AuthUser user) {
        return chatService.chat(request, user);
    }

    @GetMapping("/latest")
    public ConversationResponse latest(@AuthenticationPrincipal AuthUser user) {
        return chatService.latest(user);
    }
}
