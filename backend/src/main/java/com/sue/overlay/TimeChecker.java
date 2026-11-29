package com.sue.overlay;

import com.github.mrbean355.dota2.server.GameStateServer;
import com.sue.overlay.service.GameStatePersistenceService;
import com.sue.overlay.service.LiveState;
import com.sue.overlay.service.LiveStateService;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class TimeChecker {

    private static final Logger log = LoggerFactory.getLogger(TimeChecker.class);
    private static final int DOTA_GSI_PORT = 44444;

    private final GameStatePersistenceService persistenceService;
    private final LiveStateService liveState;

    public TimeChecker(GameStatePersistenceService persistenceService, LiveStateService liveState) {
        this.persistenceService = persistenceService;
        this.liveState = liveState;
    }

    @PostConstruct
    public void start() {
        log.info("Запуск Dota 2 GSI сервера на порту {}", DOTA_GSI_PORT);

        GameStateServer.create(DOTA_GSI_PORT)
                .setSpectatingListener(gameState -> {
                    // 1. Сначала live-поток: оверлею БД не нужна
                    try {
                        Integer clock = gameState.getMap() != null ? gameState.getMap().getClockTime() : null;
                        List<LiveState.LiveEvent> events = gameState.getEvents() == null ? List.of()
                                : gameState.getEvents().stream()
                                .map(e -> new LiveState.LiveEvent(String.valueOf(e.getEventType()), e.getGameTime()))
                                .toList();
                        liveState.publish("state", new LiveState(clock, events));
                    } catch (Exception ex) {
                        log.warn("Не удалось опубликовать live-состояние", ex);
                    }

                    // 2. Потом история в БД
                    if (gameState.getMap() != null) {
                        persistenceService.saveSnapshot(gameState);
                    }
                    persistenceService.saveEvents(gameState);
                })
                .startAsync();
    }
}
