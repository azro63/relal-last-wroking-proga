package com.sue.overlay.service;

import java.io.BufferedReader;
import java.io.InputStreamReader;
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
                    try (Socket client = serverSocket.accept()) {
                        handleClient(client);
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
        try (BufferedReader in = new BufferedReader(new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8))) {
            // GSI отправляет длину контента в заголовках, но для простоты читаем всё до конца потока
            // В реальном GSI сообщения разделены \n и имеют Content-Length.
            // Библиотека dota2-gsi делает это за нас, но мы напишем простой парсер.
            StringBuilder payload = new StringBuilder();
            int contentLength = -1;
            String line;
            
            // Читаем заголовки
            while ((line = in.readLine()) != null) {
                if (line.isEmpty()) break; // Конец заголовков
                if (line.toLowerCase().startsWith("content-length:")) {
                    contentLength = Integer.parseInt(line.substring(15).trim());
                }
            }
            
            // Читаем тело
            if (contentLength > 0) {
                char[] buffer = new char[contentLength];
                int read = 0;
                while (read < contentLength) {
                    int r = in.read(buffer, read, contentLength - read);
                    if (r == -1) break;
                    read += r;
                }
                payload.append(buffer, 0, read);
            } else {
                // Если Content-Length нет, читаем до конца
                while ((line = in.readLine()) != null) {
                    payload.append(line);
                }
            }

            if (payload.length() > 0) {
                String json = payload.toString().trim();
                // В GSI в конце часто стоит \0
                if (json.endsWith("\0")) json = json.substring(0, json.length() - 1);
                
                if (!json.isEmpty()) {
                    processJson(json);
                }
            }
        } catch (Exception e) {
            log.error("Error handling GSI client", e);
        }
    }

    private void processJson(String json) {
        try {
            JsonNode root = objectMapper.readTree(json);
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