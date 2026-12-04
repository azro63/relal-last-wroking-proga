package com.sue.overlay.controller;

import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/observer")
public class ObserverController {

    // Храним имя героя, за которым следим (например, "npc_dota_hero_terrorblade")
    private static String currentObservedHero = "";

    @PostMapping
    public String setObserver(@RequestBody Map<String, String> body) {
        String hero = body.get("heroName");
        if (hero != null) {
            currentObservedHero = hero;
            return "Observer set to: " + hero;
        }
        return "Error: heroName required";
    }

    public static String getCurrentObservedHero() {
        return currentObservedHero;
    }
}