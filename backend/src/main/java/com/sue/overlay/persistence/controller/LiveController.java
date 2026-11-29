package com.sue.overlay.controller;

import com.sue.overlay.service.LiveStateService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
public class LiveController {

    private final LiveStateService liveState;

    public LiveController(LiveStateService liveState) {
        this.liveState = liveState;
    }

    @GetMapping(value = "/api/live", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter live() {
        return liveState.subscribe();
    }
}
