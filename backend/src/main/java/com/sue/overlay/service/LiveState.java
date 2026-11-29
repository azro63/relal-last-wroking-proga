package com.sue.overlay.service;

import java.util.List;

/** DTO для фронтенда: не зависит от структуры библиотеки GSI. */
public record LiveState(Integer clockTime, List<LiveEvent> events) {
    public record LiveEvent(String type, int gameTime) {}
}
