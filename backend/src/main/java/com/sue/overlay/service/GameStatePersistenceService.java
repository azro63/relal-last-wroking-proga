package com.sue.overlay.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.mrbean355.dota2.gamestate.SpectatingGameState;
import com.sue.overlay.persistence.entity.GameEvent;
import com.sue.overlay.persistence.entity.GameSnapshot;
import com.sue.overlay.repository.GameEventRepository;
import com.sue.overlay.repository.GameSnapshotRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class GameStatePersistenceService {

    private static final Logger log = LoggerFactory.getLogger(GameStatePersistenceService.class);
    /** Писать снимок не чаще, чем раз в N игровых секунд. */
    private static final int SNAPSHOT_INTERVAL_SEC = 10;

    private final GameSnapshotRepository snapshotRepository;
    private final GameEventRepository eventRepository;
    private final ObjectMapper objectMapper;

    private volatile Integer lastSavedClock;

    public GameStatePersistenceService(GameSnapshotRepository snapshotRepository,
                                       GameEventRepository eventRepository,
                                       ObjectMapper objectMapper) {
        this.snapshotRepository = snapshotRepository;
        this.eventRepository = eventRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void saveSnapshot(SpectatingGameState gameState) {
        if (gameState == null || gameState.getMap() == null) return;

        int clock = gameState.getMap().getClockTime();
        Integer last = lastSavedClock;
        // Если часы пошли назад (новая игра) - тоже сохраняем
        if (last != null && clock >= last && clock - last < SNAPSHOT_INTERVAL_SEC) return;
        lastSavedClock = clock;

        GameSnapshot snapshot = new GameSnapshot();
        snapshot.setClockTime(clock);
        snapshot.setCapturedAt(LocalDateTime.now());
        snapshotRepository.save(snapshot);
    }

    @Transactional
    public void saveEvents(SpectatingGameState gameState) {
        if (gameState == null || gameState.getEvents() == null || gameState.getEvents().isEmpty()) return;

        for (var dotaEvent : gameState.getEvents()) {
            GameEvent entity = new GameEvent();
            entity.setEventType(dotaEvent.getEventType());
            entity.setGameTime(dotaEvent.getGameTime());
            entity.setPayload(toJson(dotaEvent.getPayload()));
            entity.setCapturedAt(LocalDateTime.now());
            eventRepository.save(entity);

            log.info("Сохранено событие: {} на {} сек.", entity.getEventType(), entity.getGameTime());
        }
    }

    /** Валидный JSON для колонки jsonb (toString() валидным JSON не является). */
    private String toJson(Object payload) {
        if (payload == null) return null;
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            try {
                return objectMapper.writeValueAsString(payload.toString());
            } catch (JsonProcessingException ex) {
                return null;
            }
        }
    }
}
