package com.sue.overlay.service;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

@Service
public class DotaGsiServerService implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(DotaGsiServerService.class);
    private final ObjectMapper objectMapper;
    private final GameStatePersistenceService persistenceService;

    private ServerSocket serverSocket;
    private final ExecutorService executor = Executors.newCachedThreadPool();
    private final AtomicBoolean running = new AtomicBoolean(false);

    public DotaGsiServerService(ObjectMapper objectMapper, GameStatePersistenceService persistenceService) {
        this.objectMapper = objectMapper;
        this.persistenceService = persistenceService;
    }

    @Override
    public void start() {
        if (!running.compareAndSet(false, true)) return;
        executor.submit(() -> {
            try {
                serverSocket = new ServerSocket(44444);
                log.info("GSI TCP Server started on port 44444");
                while (running.get()) {
                    try {
                        Socket client = serverSocket.accept();
                        executor.submit(() -> handleClient(client));
                    } catch (Exception e) {
                        if (running.get()) log.error("Error accepting client", e);
                    }
                }
            } catch (Exception e) {
                log.error("Could not start GSI Server", e);
            }
        });
    }

    private void handleClient(Socket client) {
        log.info("Dota 2 connected to GSI");
        try (InputStream in = client.getInputStream();
             OutputStream out = client.getOutputStream()) {

            while (!client.isClosed() && running.get()) {
                // 1. Читаем заголовки (до пустой строки)
                StringBuilder headers = new StringBuilder();
                int b;
                while ((b = in.read()) != -1) {
                    headers.append((char) b);
                    if (headers.length() >= 4 && headers.substring(headers.length() - 4).equals("\r\n\r\n")) {
                        break;
                    }
                }
                if (b == -1) break; // Клиент закрыл соединение

                // 2. Ищем Content-Length
                int contentLength = 0;
                for (String line : headers.toString().split("\r\n")) {
                    if (line.toLowerCase().startsWith("content-length:")) {
                        contentLength = Integer.parseInt(line.substring(15).trim());
                        break;
                    }
                }

                // 3. Читаем тело ровно contentLength байт
                if (contentLength > 0) {
                    byte[] body = new byte[contentLength];
                    int read = 0;
                    while (read < contentLength) {
                        int r = in.read(body, read, contentLength - read);
                        if (r == -1) break;
                        read += r;
                    }
                    if (read == contentLength) {
                        String json = new String(body, StandardCharsets.UTF_8);
                        // Убираем \0 в конце, если есть
                        if (json.endsWith("\0")) {
                            json = json.substring(0, json.length() - 1);
                        }
                        processJson(json);
                    }
                }

                // 4. Отправляем ответ 200 OK (GSI этого ждёт, иначе перестанет слать)
                String response = "HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: 0\r\nConnection: keep-alive\r\n\r\n";
                out.write(response.getBytes(StandardCharsets.US_ASCII));
                out.flush();
            }
        } catch (Exception e) {
            log.error("Error handling GSI client", e);
        } finally {
            log.info("Dota 2 disconnected from GSI");
        }
    }

    private void processJson(String json) {
        try {
            JsonNode root = objectMapper.readTree(json);

            log.info("RAW JSON: {}", json);
            // Логируем ключи для проверки, что приходит
            log.info("GSI blocks: map={}, heroes={}, players={}, items={}, player={}",
                !root.path("map").isMissingNode(),
                !root.path("heroes").isMissingNode(),
                !root.path("players").isMissingNode(),
                !root.path("items").isMissingNode(),
                !root.path("player").isMissingNode());
                
            persistenceService.processRawGsi(root);
        } catch (Exception e) {
            log.error("Error processing GSI JSON", e);
        }
    }

    @Override
    public void stop() {
        running.set(false);
        try {
            if (serverSocket != null) serverSocket.close();
        } catch (Exception ignored) {}
        executor.shutdown();
    }

    @Override
    public boolean isRunning() {
        return running.get();
    }
}