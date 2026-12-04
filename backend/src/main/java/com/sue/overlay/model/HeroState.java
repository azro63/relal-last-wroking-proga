package com.sue.overlay.model;

import java.util.List;

public record HeroState(
    String name,
    String heroName,
    int level,
    int hpPercent,
    int manaPercent,
    boolean alive,
    int respawnTimer,

    Integer kills,
    Integer deaths,
    Integer assists,
    Integer gpm,
    Integer netWorth,

    List<String> items,
    boolean observed,

    // Абсолютные значения и вычисленный реген
    int health,
    int maxHealth,
    int mana,
    int maxMana,
    double hpRegen,
    double mpRegen
) {}