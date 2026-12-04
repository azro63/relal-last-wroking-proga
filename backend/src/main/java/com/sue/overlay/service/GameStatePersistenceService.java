package com.sue.overlay.service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.sue.overlay.model.DraftPayload;
import com.sue.overlay.model.GameSnapshot;
import com.sue.overlay.model.HeroState;
import com.sue.overlay.model.OverlayState;
import com.sue.overlay.repository.GameEventRepository;
import com.sue.overlay.repository.GameSnapshotRepository;

@Service
public class GameStatePersistenceService {

    private static final Logger log = LoggerFactory.getLogger(GameStatePersistenceService.class);

    private final GameSnapshotRepository snapshotRepository;
    private final GameEventRepository eventRepository;
    private final SimpMessagingTemplate messagingTemplate;

    // Хранилище для вычисления регена и определения наблюдаемого игрока
    private final Map<String, Integer> lastHp = new ConcurrentHashMap<>();
    private final Map<String, Integer> lastMp = new ConcurrentHashMap<>();
    private final Map<String, Long> lastTime = new ConcurrentHashMap<>();
    private final Map<String, Integer> lastCommands = new ConcurrentHashMap<>();
    // Последний выбранный наблюдаемый игрок (чтобы не скакать между игроками)
    private volatile String lastObservedSteamId = null;

    private static final Map<Integer, String> HERO_SLUGS = Map.ofEntries(
            Map.entry(1, "antimage"), Map.entry(2, "axe"), Map.entry(3, "bane"), Map.entry(4, "bloodseeker"),
            Map.entry(5, "crystal_maiden"), Map.entry(6, "drow_ranger"), Map.entry(7, "earthshaker"),
            Map.entry(8, "juggernaut"), Map.entry(9, "mirana"), Map.entry(10, "morphling"),
            Map.entry(11, "nevermore"), Map.entry(12, "phantom_lancer"), Map.entry(13, "puck"),
            Map.entry(14, "pudge"), Map.entry(15, "razor"), Map.entry(16, "sand_king"),
            Map.entry(17, "storm_spirit"), Map.entry(18, "sven"), Map.entry(19, "tiny"),
            Map.entry(20, "vengefulspirit"), Map.entry(21, "windrunner"), Map.entry(22, "zuus"),
            Map.entry(23, "kunkka"), Map.entry(25, "lina"), Map.entry(26, "lion"), Map.entry(27, "shadow_shaman"),
            Map.entry(28, "slardar"), Map.entry(29, "tidehunter"), Map.entry(30, "witch_doctor"),
            Map.entry(31, "lich"), Map.entry(32, "riki"), Map.entry(33, "enigma"), Map.entry(34, "tinker"),
            Map.entry(35, "sniper"), Map.entry(36, "necrolyte"), Map.entry(37, "warlock"), Map.entry(38, "beastmaster"),
            Map.entry(39, "queenofpain"), Map.entry(40, "venomancer"), Map.entry(41, "faceless_void"),
            Map.entry(42, "skeleton_king"), Map.entry(43, "death_prophet"), Map.entry(44, "phantom_assassin"),
            Map.entry(45, "pugna"), Map.entry(46, "templar_assassin"), Map.entry(47, "viper"), Map.entry(48, "luna"),
            Map.entry(49, "dragon_knight"), Map.entry(50, "dazzle"), Map.entry(51, "rattletrap"), Map.entry(52, "leshrac"),
            Map.entry(53, "furion"), Map.entry(54, "life_stealer"), Map.entry(55, "dark_seer"), Map.entry(56, "clinkz"),
            Map.entry(57, "omniknight"), Map.entry(58, "enchantress"), Map.entry(59, "huskar"), Map.entry(60, "night_stalker"),
            Map.entry(61, "broodmother"), Map.entry(62, "bounty_hunter"), Map.entry(63, "weaver"), Map.entry(64, "jakiro"),
            Map.entry(65, "batrider"), Map.entry(66, "chen"), Map.entry(67, "spectre"), Map.entry(68, "ancient_apparition"),
            Map.entry(69, "doom_bringer"), Map.entry(70, "ursa"), Map.entry(71, "spirit_breaker"), Map.entry(72, "gyrocopter"),
            Map.entry(73, "alchemist"), Map.entry(74, "invoker"), Map.entry(75, "silencer"), Map.entry(76, "obsidian_destroyer"),
            Map.entry(77, "lycan"), Map.entry(78, "brewmaster"), Map.entry(79, "shadow_demon"), Map.entry(80, "lone_druid"),
            Map.entry(81, "chaos_knight"), Map.entry(82, "meepo"), Map.entry(83, "treant"), Map.entry(84, "ogre_magi"),
            Map.entry(85, "undying"), Map.entry(86, "rubick"), Map.entry(87, "disruptor"), Map.entry(88, "nyx_assassin"),
            Map.entry(89, "naga_siren"), Map.entry(90, "keeper_of_the_light"), Map.entry(91, "wisp"), Map.entry(92, "visage"),
            Map.entry(93, "slark"), Map.entry(94, "medusa"), Map.entry(95, "troll_warlord"), Map.entry(96, "centaur"),
            Map.entry(97, "magnataur"), Map.entry(98, "shredder"), Map.entry(99, "bristleback"), Map.entry(100, "tusk"),
            Map.entry(101, "skywrath_mage"), Map.entry(102, "abaddon"), Map.entry(103, "elder_titan"), Map.entry(104, "legion_commander"),
            Map.entry(105, "techies"), Map.entry(106, "ember_spirit"), Map.entry(107, "earth_spirit"), Map.entry(108, "abyssal_underlord"),
            Map.entry(109, "terrorblade"), Map.entry(110, "phoenix"), Map.entry(111, "oracle"), Map.entry(112, "winter_wyvern"),
            Map.entry(113, "arc_warden"), Map.entry(114, "monkey_king"), Map.entry(115, "dark_willow"), Map.entry(116, "pangolier"),
            Map.entry(117, "grimstroke"), Map.entry(118, "hoodwink"), Map.entry(119, "void_spirit"), Map.entry(120, "snapfire"),
            Map.entry(121, "mars"), Map.entry(122, "dawnbreaker"), Map.entry(123, "marci"), Map.entry(124, "primal_beast"),
            Map.entry(125, "muerta"), Map.entry(126, "ringmaster"), Map.entry(127, "kez")
    );

    public GameStatePersistenceService(GameSnapshotRepository snapshotRepository,
                                       GameEventRepository eventRepository,
                                       SimpMessagingTemplate messagingTemplate) {
        this.snapshotRepository = snapshotRepository;
        this.eventRepository = eventRepository;
        this.messagingTemplate = messagingTemplate;
    }

    public void processRawGsi(JsonNode root) {
        if (root == null || root.path("map").isMissingNode()) return;

        JsonNode mapNode = root.path("map");
        int clockTime = mapNode.path("clock_time").asInt(0);
        int gameTime = mapNode.path("game_time").asInt(0);
        boolean daytime = mapNode.path("daytime").asBoolean(true);
        String winTeam = mapNode.path("win_team").asText(null);

        saveSnapshot(clockTime, gameTime, daytime, winTeam);

        OverlayState overlayState = buildOverlayState(root);
        messagingTemplate.convertAndSend("/topic/overlay", overlayState);

        DraftPayload draftPayload = buildDraftPayload(root);
        if (draftPayload != null) {
            messagingTemplate.convertAndSend("/topic/draft", draftPayload);
        }
    }

    private void saveSnapshot(int clockTime, int gameTime, boolean daytime, String winTeam) {
        try {
            GameSnapshot snapshot = new GameSnapshot(
                    null, clockTime, gameTime, daytime, winTeam, LocalDateTime.now(ZoneOffset.UTC)
            );
            snapshotRepository.save(snapshot);
        } catch (Exception e) {
            log.error("Failed to save snapshot", e);
        }
    }

    private OverlayState buildOverlayState(JsonNode root) {
        List<HeroState> radiantHeroes = new ArrayList<>();
        List<HeroState> direHeroes = new ArrayList<>();
        double radiantEco = 0;
        double direEco = 0;

        JsonNode mapNode = root.path("map");
        JsonNode heroesNode = root.path("hero");
        JsonNode playersNode = root.path("player");
        JsonNode itemsNode = root.path("items");

        // 1. Пытаемся получить steamid наблюдаемого игрока из корня
        String observedSteamId = root.path("player").path("steamid").asText(null);
        // 2. Если пусто — определяем по активности
        if (observedSteamId == null || observedSteamId.isEmpty()) {
            observedSteamId = detectObservedByActivity(root);
        }
        // 3. Если и так не нашли — оставляем предыдущего, чтобы не дёргать оверлей
        if (observedSteamId == null || observedSteamId.isEmpty()) {
            observedSteamId = lastObservedSteamId;
        } else {
            lastObservedSteamId = observedSteamId;
        }

        // Radiant (team2)
        JsonNode radiantPlayers = playersNode.path("team2");
        for (int i = 0; i < 5; i++) {
            String key = "player" + i;
            JsonNode p = radiantPlayers.path(key);
            JsonNode h = heroesNode.path("team2").path(key);
            JsonNode items = itemsNode.path("team2").path(key);
            if (p.isMissingNode()) continue;

            HeroState hs = mapHero(p, h, items, observedSteamId);
            radiantHeroes.add(hs);
            radiantEco += p.path("net_worth").asDouble(0);
        }

        // Dire (team3)
        JsonNode direPlayers = playersNode.path("team3");
        for (int i = 0; i < 5; i++) {
            String key = "player" + (i + 5);
            JsonNode p = direPlayers.path(key);
            JsonNode h = heroesNode.path("team3").path(key);
            JsonNode items = itemsNode.path("team3").path(key);
            if (p.isMissingNode()) continue;

            HeroState hs = mapHero(p, h, items, observedSteamId);
            direHeroes.add(hs);
            direEco += p.path("net_worth").asDouble(0);
        }

        return new OverlayState(
                mapNode.path("clock_time").asInt(0),
                mapNode.path("daytime").asBoolean(true),
                mapNode.path("radiant_score").asInt(0),
                mapNode.path("dire_score").asInt(0),
                radiantEco,
                direEco,
                radiantHeroes,
                direHeroes
        );
    }

    /**
     * Определяет наблюдаемого игрока по активности (commands_issued).
     * Если игрок «только что» отдал команду — приоритет у него.
     * Если никто не активен — возвращаем последнего, чтобы оверлей не дёргался.
     */
    private String detectObservedByActivity(JsonNode root) {
        JsonNode players = root.path("player");
        String bestSteamId = null;
        int bestScore = -1;

        for (String team : new String[]{"team2", "team3"}) {
            JsonNode teamPlayers = players.path(team);
            if (teamPlayers.isMissingNode()) continue;

            for (int i = 0; i < 5; i++) {
                JsonNode p = teamPlayers.path("player" + i);
                if (p.isMissingNode()) continue;

                String steamId = p.path("steamid").asText("");
                if (steamId.isEmpty()) continue;

                int commands = p.path("commands_issued").asInt(0);
                int prev = lastCommands.getOrDefault(steamId, commands);
                int delta = Math.max(0, commands - prev);
                lastCommands.put(steamId, commands);

                // Прирост команд = активность в этом пакете. Если все молчат — берём с наибольшим total.
                int score = delta * 10_000 + commands;
                if (score > bestScore) {
                    bestScore = score;
                    bestSteamId = steamId;
                }
            }
        }
        return bestSteamId;
    }

    private HeroState mapHero(JsonNode player, JsonNode hero, JsonNode items, String observedSteamId) {
        String playerName = player.path("name").asText("Player");
        String steamId = player.path("steamid").asText("");
        boolean observed = observedSteamId != null && !observedSteamId.isEmpty() && observedSteamId.equals(steamId);

        String heroName = hero.path("name").asText("default");
        int level = hero.path("level").asInt(0);
        int hpPercent = hero.path("health_percent").asInt(0);
        int manaPercent = hero.path("mana_percent").asInt(0);
        boolean alive = hero.path("alive").asBoolean(false);
        int respawnTimer = hero.path("respawn_seconds").asInt(0);

        // Абсолютные значения HP/MP
        int health = hero.path("health").asInt(0);
        int maxHealth = hero.path("max_health").asInt(0);
        int mana = hero.path("mana").asInt(0);
        int maxMana = hero.path("max_mana").asInt(0);

        // Реген = разница между пакетами / время между пакетами
        double hpRegen = 0.0;
        double mpRegen = 0.0;
        long now = System.currentTimeMillis();
        Long prevTime = lastTime.get(steamId);
        Integer prevHp = lastHp.get(steamId);
        Integer prevMp = lastMp.get(steamId);
        if (prevTime != null && prevHp != null && prevMp != null) {
            long dt = now - prevTime;
            if (dt > 50 && dt < 5000) { // игнорируем слишком частые/редкие пакеты
                double secs = dt / 1000.0;
                hpRegen = (health - prevHp) / secs;
                mpRegen = (mana - prevMp) / secs;
            }
        }
        lastHp.put(steamId, health);
        lastMp.put(steamId, mana);
        lastTime.put(steamId, now);

        Integer kills = player.path("kills").asInt(0);
        Integer deaths = player.path("deaths").asInt(0);
        Integer assists = player.path("assists").asInt(0);
        Integer gpm = player.path("gpm").asInt(0);
        Integer netWorth = player.path("net_worth").asInt(0);

        // Предметы по имени
        List<String> itemsList = new ArrayList<>();
        for (int s = 0; s < 6; s++) {
            JsonNode slot = items.path("slot" + s);
            String itemName = slot.path("name").asText("empty");
            itemsList.add("empty".equals(itemName) ? null : itemName);
        }

        return new HeroState(
                playerName, heroName, level, hpPercent, manaPercent, alive, respawnTimer,
                kills, deaths, assists, gpm, netWorth, itemsList, observed,
                health, maxHealth, mana, maxMana, hpRegen, mpRegen
        );
    }

    private DraftPayload buildDraftPayload(JsonNode root) {
        JsonNode draftNode = root.path("draft");
        if (draftNode.isMissingNode() || draftNode.isEmpty()) return null;

        JsonNode mapNode = root.path("map");
        int clockTime = mapNode.path("clock_time").asInt(0);
        int activeTeam = draftNode.path("active_team").asInt(0);

        String matchState;
        if (activeTeam == 2 || activeTeam == 3) matchState = "HERO_SELECTION";
        else if (clockTime < 0) matchState = "PRE_GAME";
        else if (clockTime > 0) matchState = "GAME_IN_PROGRESS";
        else matchState = "HERO_SELECTION";

        List<DraftPayload.HeroDto> radPicks = extractHeroes(draftNode.path("team2").path("pick"));
        List<DraftPayload.HeroDto> radBans = extractHeroes(draftNode.path("team2").path("ban"));
        List<DraftPayload.HeroDto> dirPicks = extractHeroes(draftNode.path("team3").path("pick"));
        List<DraftPayload.HeroDto> dirBans = extractHeroes(draftNode.path("team3").path("ban"));

        int activeTime = draftNode.path("active_team_time_remaining").asInt(0);
        int radBonus = draftNode.path("team2").path("bonus_time").asInt(130);
        int direBonus = draftNode.path("team3").path("bonus_time").asInt(130);

        DraftPayload.DraftData draftData = new DraftPayload.DraftData(
                activeTeam, activeTime, radBonus, direBonus,
                new DraftPayload.TeamData(radPicks, radBans),
                new DraftPayload.TeamData(dirPicks, dirBans)
        );

        return new DraftPayload(new DraftPayload.MatchInfo(matchState, clockTime), draftData);
    }

    private List<DraftPayload.HeroDto> extractHeroes(JsonNode arr) {
        List<DraftPayload.HeroDto> list = new ArrayList<>();
        if (!arr.isArray()) return list;
        for (JsonNode node : arr) {
            int id = node.asInt(0);
            if (id > 0) {
                String slug = HERO_SLUGS.getOrDefault(id, "default");
                list.add(new DraftPayload.HeroDto(slug, slug));
            }
        }
        return list;
    }
}