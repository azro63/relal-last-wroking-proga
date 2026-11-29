package com.sue.overlay.service;

import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

@Service
public class LiveStateService {

    private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();
    private volatile Object lastState;

    public SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(0L);
        emitters.add(emitter);
        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> emitters.remove(emitter));
        emitter.onError(ex -> emitters.remove(emitter));
        Object snapshot = lastState;
        if (snapshot != null) send(emitter, "state", snapshot);
        return emitter;
    }

    /** Публикует событие всем подписчикам. Для "state" запоминает последнее значение. */
    public void publish(String name, Object data) {
        if ("state".equals(name)) lastState = data;
        for (SseEmitter e : emitters) send(e, name, data);
    }

    private void send(SseEmitter emitter, String name, Object data) {
        try {
            emitter.send(SseEmitter.event().name(name).data(data));
        } catch (IOException | IllegalStateException ex) {
            emitters.remove(emitter);
        }
    }
}
