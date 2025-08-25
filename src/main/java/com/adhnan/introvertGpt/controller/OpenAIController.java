package com.adhnan.introvertGpt.controller;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import jakarta.servlet.http.HttpSession;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/openai")
@CrossOrigin(origins = "*", maxAge = 3600)
public class OpenAIController {
    
    @Autowired
    OpenAiChatModel chatModel;
    
    // In-memory storage for character data (use Redis in production)
    private final Map<String, CharacterData> characterStorage = new ConcurrentHashMap<>();
    
    // Method 1: Endpoint that receives character data with conversation history
    @PostMapping("/chat-with-character")
    public ResponseEntity<String> getChatResponseWithCharacter(@RequestBody ChatWithCharacterRequest request) {
        try {
            // Print character details and conversation to console
            System.out.println("=== CHARACTER DETAILS ===");
            System.out.println("Character ID: " + request.getCharacter().getId());
            System.out.println("Character Name: " + request.getCharacter().getName());
            System.out.println("Character Description: " + request.getCharacter().getDescription());
            System.out.println("Character Greeting: " + request.getCharacter().getGreeting());
            System.out.println("Current Message: " + request.getMessage());
            
            // Print conversation history
            if (request.getConversationHistory() != null && !request.getConversationHistory().isEmpty()) {
                System.out.println("=== CONVERSATION HISTORY ===");
                for (int i = 0; i < request.getConversationHistory().size(); i++) {
                    ConversationMessage msg = request.getConversationHistory().get(i);
                    System.out.println((i + 1) + ". [" + msg.getRole() + "]: " + msg.getContent());
                }
                System.out.println("============================");
            } else {
                System.out.println("No conversation history (first message)");
            }
            System.out.println("========================");
            
            // Validate input
            if (request.getMessage() == null || request.getMessage().trim().isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Message cannot be empty");
            }
            
            // Create system message using character description as main personality
            String systemPrompt = String.format(
                "You are %s. %s Remember the conversation context and respond accordingly.",
                request.getCharacter().getName(),
                request.getCharacter().getDescription()
            );
            
            // Build conversation context for AI
            List<org.springframework.ai.chat.messages.Message> chatMessages = new java.util.ArrayList<>();
            
            // Add system message
            chatMessages.add(new SystemMessage(systemPrompt));
            
            // Add conversation history
            if (request.getConversationHistory() != null) {
                for (ConversationMessage historyMsg : request.getConversationHistory()) {
                    if ("user".equals(historyMsg.getRole())) {
                        chatMessages.add(new UserMessage(historyMsg.getContent()));
                    } else {
                        chatMessages.add(new org.springframework.ai.chat.messages.AssistantMessage(historyMsg.getContent()));
                    }
                }
            }
            
            // Add current user message
            chatMessages.add(new UserMessage(request.getMessage()));
            
            // Create prompt with full conversation context
            Prompt prompt = new Prompt(chatMessages);
            
            // Get response
            ChatResponse response = chatModel.call(prompt);
            String aiResponse = response.getResult().getOutput().getText();
            
            // Log the AI response
            System.out.println("AI Response: " + aiResponse);
            
            if (aiResponse == null || aiResponse.trim().isEmpty()) {
                aiResponse = "hmm, thinking...";
            }
            
            return ResponseEntity.ok(aiResponse);
            
        } catch (Exception e) {
            System.err.println("Error processing message: " + e.getMessage());
            e.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("oops, brain fog moment...");
        }
    }
    
    // Method 2: Initialize character in session, then use regular chat
    @PostMapping("/initialize-character")
    public ResponseEntity<String> initializeCharacter(@RequestBody InitializeCharacterRequest request, 
                                                     HttpSession session) {
        try {
            // Print character details to console
            System.out.println("=== INITIALIZING CHARACTER ===");
            System.out.println("Session ID: " + session.getId());
            System.out.println("Character ID: " + request.getCharacter().getId());
            System.out.println("Character Name: " + request.getCharacter().getName());
            System.out.println("Character Description: " + request.getCharacter().getDescription());
            System.out.println("Character Greeting: " + request.getCharacter().getGreeting());
            System.out.println("===============================");
            
            // Store character in session
            session.setAttribute("character", request.getCharacter());
            
            // Also store in memory map with session ID
            characterStorage.put(session.getId(), request.getCharacter());
            
            return ResponseEntity.ok("Character initialized successfully");
            
        } catch (Exception e) {
            System.err.println("Error initializing character: " + e.getMessage());
            e.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Failed to initialize character");
        }
    }
    
    // Method 3: Get character by ID from URL path
    @GetMapping("/{characterId}/{message}")
    public ResponseEntity<String> getAnswerWithCharacterId(@PathVariable String characterId, 
                                                          @PathVariable String message) {
        try {
            String decodedMessage = URLDecoder.decode(message, StandardCharsets.UTF_8);
            
            // Print character ID and message to console
            System.out.println("=== CHAT WITH CHARACTER ID ===");
            System.out.println("Character ID: " + characterId);
            System.out.println("User Message: " + decodedMessage);
            
            // You can fetch character details from database using characterId
            // For now, just log the ID
            CharacterData character = getCharacterById(characterId); // Implement this method
            
            if (character != null) {
                System.out.println("Found Character: " + character.getName());
                System.out.println("Character Description: " + character.getDescription());
            } else {
                System.out.println("Character not found for ID: " + characterId);
            }
            
            System.out.println("==============================");
            
            // Validate input
            if (decodedMessage == null || decodedMessage.trim().isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Message cannot be empty");
            }
            
            // Create system message using character info if found
            String systemPrompt = character != null 
                ? String.format("You are %s. %s Remember the conversation context and respond accordingly.",
                               character.getName(), character.getDescription())
                : "You are a helpful assistant. Remember the conversation context and respond accordingly.";
            
            SystemMessage systemMessage = new SystemMessage(systemPrompt);
            UserMessage userMessage = new UserMessage(decodedMessage);
            
            Prompt prompt = new Prompt(List.of(systemMessage, userMessage));
            ChatResponse response = chatModel.call(prompt);
            String aiResponse = response.getResult().getOutput().getText();
            
            System.out.println("AI Response: " + aiResponse);
            
            if (aiResponse == null || aiResponse.trim().isEmpty()) {
                aiResponse = "hmm, thinking...";
            }
            
            return ResponseEntity.ok(aiResponse);
            
        } catch (Exception e) {
            System.err.println("Error processing message: " + e.getMessage());
            e.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("oops, brain fog moment...");
        }
    }
    
    // Enhanced original endpoint that uses session character data
    @GetMapping("/{message}")
    public ResponseEntity<String> getAnswer(@PathVariable String message, HttpSession session) {
        try {
            String decodedMessage = URLDecoder.decode(message, StandardCharsets.UTF_8);
            
            // Try to get character from session
            CharacterData character = (CharacterData) session.getAttribute("character");
            
            System.out.println("=== PROCESSING MESSAGE ===");
            System.out.println("Session ID: " + session.getId());
            System.out.println("User Message: " + decodedMessage);
            
            if (character != null) {
                System.out.println("Using Character: " + character.getName());
                System.out.println("Character Description: " + character.getDescription());
            } else {
                System.out.println("No character found in session, using default behavior");
            }
            System.out.println("==========================");
            
            // Rest of your existing logic...
            // (same as before, but now you have character data if available)
            
            String systemPrompt = character != null 
                ? String.format("You are %s. %s Remember the conversation context and respond accordingly.",
                               character.getName(), character.getDescription())
                : "You are a helpful assistant. Remember the conversation context and respond accordingly.";
            
            SystemMessage systemMessage = new SystemMessage(systemPrompt);
            UserMessage userMessage = new UserMessage(decodedMessage);
            
            Prompt prompt = new Prompt(List.of(systemMessage, userMessage));
            ChatResponse response = chatModel.call(prompt);
            String aiResponse = response.getResult().getOutput().getText();
            
            System.out.println("AI Response: " + aiResponse);
            
            if (aiResponse == null || aiResponse.trim().isEmpty()) {
                aiResponse = "hmm, thinking...";
            }
            
            return ResponseEntity.ok(aiResponse);
            
        } catch (Exception e) {
            System.err.println("Error processing message: " + e.getMessage());
            e.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("oops, brain fog moment...");
        }
    }
    
    // Helper method to get character by ID (implement based on your data storage)
    private CharacterData getCharacterById(String characterId) {
        // TODO: Implement database lookup or other storage mechanism
        // For now, return null - you'll need to implement this based on how you store characters
        return null;
    }
    
    // DTO Classes
    public static class ChatWithCharacterRequest {
        private String message;
        private CharacterData character;
        private List<ConversationMessage> conversationHistory;
        
        // Getters and setters
        public String getMessage() { return message; }
        public void setMessage(String message) { this.message = message; }
        public CharacterData getCharacter() { return character; }
        public void setCharacter(CharacterData character) { this.character = character; }
        public List<ConversationMessage> getConversationHistory() { return conversationHistory; }
        public void setConversationHistory(List<ConversationMessage> conversationHistory) { 
            this.conversationHistory = conversationHistory; 
        }
    }
    
    public static class ConversationMessage {
        private String role; // "user" or "assistant"
        private String content;
        private String timestamp;
        
        // Constructors
        public ConversationMessage() {}
        
        public ConversationMessage(String role, String content, String timestamp) {
            this.role = role;
            this.content = content;
            this.timestamp = timestamp;
        }
        
        // Getters and setters
        public String getRole() { return role; }
        public void setRole(String role) { this.role = role; }
        public String getContent() { return content; }
        public void setContent(String content) { this.content = content; }
        public String getTimestamp() { return timestamp; }
        public void setTimestamp(String timestamp) { this.timestamp = timestamp; }
    }
    
    public static class InitializeCharacterRequest {
        private CharacterData character;
        
        public CharacterData getCharacter() { return character; }
        public void setCharacter(CharacterData character) { this.character = character; }
    }
    
    public static class CharacterData {
        private String id;
        private String name;
        private String description;
        private String greeting;
        
        // Default constructor
        public CharacterData() {}
        
        // Getters and setters
        public String getId() { return id; }
        public void setId(String id) { this.id = id; }
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
        public String getGreeting() { return greeting; }
        public void setGreeting(String greeting) { this.greeting = greeting; }
        
        @Override
        public String toString() {
            return "CharacterData{" +
                    "id='" + id + '\'' +
                    ", name='" + name + '\'' +
                    ", description='" + description + '\'' +
                    ", greeting='" + greeting + '\'' +
                    '}';
        }
    }
}