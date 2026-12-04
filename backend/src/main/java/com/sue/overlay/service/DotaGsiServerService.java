package com.sue.overlay.service;

// Новые импорты для версии 3.0.0
import com.github.mrbean355.dota2.gamestate.GameState;
import com.github.mrbean355.dota2.server.GameStateServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import jakarta.annotation.PostConstruct;

@Service
public class DotaGsiServerService {

    private static final Logger log = LoggerFactory.getLogger(DotaGsiServerService.class);

    private final GameStatePersistenceService persistenceService;

    public DotaGsiServerService(GameStatePersistenceService persistenceService) {
        this.persistenceService = persistenceService;
    }

    @PostConstruct
    public void startGsiServer() {
        log.info("Starting GSI server on port 44444...");
        GameStateServer.create(44444)
                .setSpectatingListener(gameState -> {
                    log.info("GSI data received: map={}, players={}, heroes={}",
                            gameState.getMap() != null,
                            gameState.getPlayers() != null,
                            gameState.getHeroes() != null);
                    persistenceService.processGameState(gameState);
                })
                .startAsync();
        log.info("GSI server started successfully on port 44444");
    }
}
