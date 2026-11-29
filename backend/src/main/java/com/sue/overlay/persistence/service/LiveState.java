package com.sue.overlay.service;

import java.util.List;


public record LiveState(Integer clockTime, List<LiveEvent> events) {
    public record LiveEvent(String type, int gameTime) {}
}
