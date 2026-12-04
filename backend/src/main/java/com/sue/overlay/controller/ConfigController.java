package com.sue.overlay.controller;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Общий конфиг оверлеев (этап, команды, счёт, расписание, цвета).
 * Тело запроса и ответа — обычная строка JSON: так не нужен Jackson-конвертер для JsonNode
 * (именно он давал 500 "Type definition error: JsonNode"). Разбор делаем сами через ObjectMapper.
 * Хранится в памяти и в файле (overlay-config.json, путь можно задать переменной OVERLAY_CONFIG).
 */
@RestController
@RequestMapping(value = "/api/config", produces = MediaType.APPLICATION_JSON_VALUE)
public class ConfigController {

    private static final Logger log = LoggerFactory.getLogger(ConfigController.class);

    private final Path file = Path.of(System.getenv().getOrDefault("OVERLAY_CONFIG", "overlay-config.json"));
    private final ObjectMapper mapper;
    private final SimpMessagingTemplate messaging;
    private final AtomicLong version = new AtomicLong();
    private volatile String current = "{}";

    public ConfigController(ObjectMapper mapper, SimpMessagingTemplate messaging) {
        this.mapper = mapper;
        this.messaging = messaging;
        try {
            if (Files.exists(file)) {
                String json = Files.readString(file, StandardCharsets.UTF_8);
                if (mapper.readTree(json).isObject()) current = json;
            }
        } catch (Exception e) {
            log.warn("Не удалось прочитать {}: {}", file, e.toString());
        }
        log.info("Конфиг оверлеев: {}", file.toAbsolutePath());
    }

    @GetMapping
    public String get() {
        return current;
    }

    @PostMapping(consumes = MediaType.ALL_VALUE)
    public ResponseEntity<String> set(@RequestBody String body) {
        try {
            JsonNode node = mapper.readTree(body);
            if (node == null || !node.isObject()) return error(HttpStatus.BAD_REQUEST, "Ожидается JSON-объект");
            current = mapper.writeValueAsString(node);
        } catch (Exception e) {
            return error(HttpStatus.BAD_REQUEST, "Некорректный JSON: " + e.getMessage());
        }
        try {
            Path parent = file.toAbsolutePath().getParent();
            if (parent != null) Files.createDirectories(parent);
            Files.writeString(file, current, StandardCharsets.UTF_8);
        } catch (Exception e) {
            log.warn("Не удалось сохранить {} (настройки применены, но после перезапуска пропадут): {}", file, e.toString());
        }
        try {
            messaging.convertAndSend("/topic/config", "v" + version.incrementAndGet());
        } catch (RuntimeException e) {
            log.warn("Не удалось разослать /topic/config: {}", e.toString());
        }
        return ResponseEntity.ok(current);
    }

    private ResponseEntity<String> error(HttpStatus status, String msg) {
        try {
            return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON)
                    .body(mapper.writeValueAsString(Map.of("error", msg)));
        } catch (Exception e) {
            return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body("{\"error\":\"error\"}");
        }
    }
}
