package com.sue.overlay.service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.sue.overlay.controller.ObserverController;
import com.sue.overlay.model.DraftPayload;
import com.sue.overlay.model.GameSnapshot;
import com.sue.overlay.model.HeroState;
import com.sue.overlay.model.OverlayState;
import com.sue.overlay.repository.GameSnapshotRepository;

@Service
public class GameStatePersistenceService {

    private static final Logger log = LoggerFactory.getLogger(GameStatePersistenceService.class);
    private static final int DEFAULT_BONUS_TIME = 130;

    private final GameSnapshotRepository snapshotRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private volatile long lastSnapshotMs = 0;

    /** id героя -> slug (формат "id=slug,"). */
    private static final Map<Integer, String> HERO_SLUGS = new HashMap<>();
    static {
        String all = "1=antimage,2=axe,3=bane,4=bloodseeker,5=crystal_maiden,6=drow_ranger,7=earthshaker,8=juggernaut,9=mirana,10=morphling,"
            + "11=nevermore,12=phantom_lancer,13=puck,14=pudge,15=razor,16=sand_king,17=storm_spirit,18=sven,19=tiny,20=vengefulspirit,"
            + "21=windrunner,22=zuus,23=kunkka,25=lina,26=lion,27=shadow_shaman,28=slardar,29=tidehunter,30=witch_doctor,31=lich,32=riki,"
            + "33=enigma,34=tinker,35=sniper,36=necrolyte,37=warlock,38=beastmaster,39=queenofpain,40=venomancer,41=faceless_void,"
            + "42=skeleton_king,43=death_prophet,44=phantom_assassin,45=pugna,46=templar_assassin,47=viper,48=luna,49=dragon_knight,"
            + "50=dazzle,51=rattletrap,52=leshrac,53=furion,54=life_stealer,55=dark_seer,56=clinkz,57=omniknight,58=enchantress,59=huskar,"
            + "60=night_stalker,61=broodmother,62=bounty_hunter,63=weaver,64=jakiro,65=batrider,66=chen,67=spectre,68=ancient_apparition,"
            + "69=doom_bringer,70=ursa,71=spirit_breaker,72=gyrocopter,73=alchemist,74=invoker,75=silencer,76=obsidian_destroyer,77=lycan,"
            + "78=brewmaster,79=shadow_demon,80=lone_druid,81=chaos_knight,82=meepo,83=treant,84=ogre_magi,85=undying,86=rubick,87=disruptor,"
            + "88=nyx_assassin,89=naga_siren,90=keeper_of_the_light,91=wisp,92=visage,93=slark,94=medusa,95=troll_warlord,96=centaur,"
            + "97=magnataur,98=shredder,99=bristleback,100=tusk,101=skywrath_mage,102=abaddon,103=elder_titan,104=legion_commander,"
            + "105=techies,106=ember_spirit,107=earth_spirit,108=abyssal_underlord,109=terrorblade,110=phoenix,111=oracle,112=winter_wyvern,"
            + "113=arc_warden,114=monkey_king,115=dark_willow,116=pangolier,117=grimstroke,118=hoodwink,119=void_spirit,120=snapfire,"
            + "121=mars,122=dawnbreaker,123=marci,124=primal_beast,125=muerta,126=ringmaster,127=kez";
        for (String p : all.split(",")) {
            String[] kv = p.split("=");
            HERO_SLUGS.put(Integer.parseInt(kv[0]), kv[1]);
        }
    }

    public GameStatePersistenceService(GameSnapshotRepository snapshotRepository,
                                       SimpMessagingTemplate messagingTemplate) {
        this.snapshotRepository = snapshotRepository;
        this.messagingTemplate = messagingTemplate;
    }

    public void processRawGsi(JsonNode root) {
        if (root == null) return;

        JsonNode mapNode = root.path("map");
        if (!mapNode.isMissingNode()) {
            int clockTime = mapNode.path("clock_time").asInt(0);
            int gameTime = mapNode.path("game_time").asInt(0);
            boolean daytime = mapNode.path("daytime").asBoolean(true);
            String winTeam = mapNode.path("win_team").asText(null);

            // снапшот не чаще раза в 5 секунд, "none" не сохраняем
            long now = System.currentTimeMillis();
            if (now - lastSnapshotMs >= 5000) {
                lastSnapshotMs = now;
                try {
                    saveSnapshot(clockTime, gameTime, daytime, "none".equals(winTeam) ? null : winTeam);
                } catch (Exception e) {
                    log.warn("Снапшот не сохранён (Redis недоступен?): {}", e.toString());
                }
            }
            messagingTemplate.convertAndSend("/topic/overlay", buildOverlayState(root));
        }

        // драфт приходит и без блока map, поэтому отправляем независимо
        DraftPayload draft = buildDraftPayload(root);
        if (draft != null) messagingTemplate.convertAndSend("/topic/draft", draft);
    }

    private void saveSnapshot(int clockTime, int gameTime, boolean daytime, String winTeam) {
        snapshotRepository.save(new GameSnapshot(null, clockTime, gameTime, daytime, winTeam, LocalDateTime.now(ZoneOffset.UTC)));
    }

    private OverlayState buildOverlayState(JsonNode root) {
        List<HeroState> rad = new ArrayList<>(), dire = new ArrayList<>();
        double radEco = 0, direEco = 0;
        JsonNode map = root.path("map"), heroes = root.path("hero"), players = root.path("player"), items = root.path("items");

        for (int i = 0; i < 5; i++) {
            String key = "player" + i;
            JsonNode p = players.path("team2").path(key);
            if (p.isMissingNode()) continue;
            rad.add(mapHero(p, heroes.path("team2").path(key), items.path("team2").path(key)));
            radEco += p.path("net_worth").asDouble(0);
        }
        for (int i = 0; i < 5; i++) {
            String key = "player" + (i + 5);
            JsonNode p = players.path("team3").path(key);
            if (p.isMissingNode()) continue;
            dire.add(mapHero(p, heroes.path("team3").path(key), items.path("team3").path(key)));
            direEco += p.path("net_worth").asDouble(0);
        }
        return new OverlayState(map.path("clock_time").asInt(0), map.path("daytime").asBoolean(true),
                map.path("radiant_score").asInt(0), map.path("dire_score").asInt(0), radEco, direEco, rad, dire);
    }

    private HeroState mapHero(JsonNode player, JsonNode hero, JsonNode items) {
        String heroName = hero.path("name").asText("default");
        int hpPercent = hero.path("health_percent").asInt(0);
        int manaPercent = hero.path("mana_percent").asInt(0);

        String manualObs = ObserverController.getCurrentObservedHero();
        boolean observed = manualObs != null && !manualObs.isEmpty() && manualObs.equals(heroName);

        List<String> itemsList = new ArrayList<>();
        for (int s = 0; s < 6; s++) {
            String n = items.path("slot" + s).path("name").asText("empty");
            itemsList.add("empty".equals(n) ? null : n);
        }

        int health = hero.path("health").asInt(0), maxHealth = hero.path("max_health").asInt(0);
        if (maxHealth == 0 && health > 0 && hpPercent > 0) maxHealth = Math.round(health * 100f / hpPercent);
        int mana = hero.path("mana").asInt(0), maxMana = hero.path("max_mana").asInt(0);
        if (maxMana == 0 && mana > 0 && manaPercent > 0) maxMana = Math.round(mana * 100f / manaPercent);

        return new HeroState(
                player.path("name").asText("Player"), heroName, hero.path("level").asInt(0), hpPercent, manaPercent,
                hero.path("alive").asBoolean(false), hero.path("respawn_seconds").asInt(0),
                player.path("kills").asInt(0), player.path("deaths").asInt(0), player.path("assists").asInt(0),
                player.path("gpm").asInt(0), player.path("net_worth").asInt(0), itemsList, observed,
                health, maxHealth, mana, maxMana, hero.path("health_regen").asDouble(0), hero.path("mana_regen").asDouble(0));
    }

    private DraftPayload buildDraftPayload(JsonNode root) {
        JsonNode d = root.path("draft");
        if (d.isMissingNode() || d.isNull()) return null;
        log.debug("GSI draft raw: {}", d);

        int clockTime = root.path("map").path("clock_time").asInt(0);
        // Реальный GSI: activeteam / activeteam_time_remaining / radiant_bonus_time. Старые имена — запасной вариант.
        int activeTeam = d.has("activeteam") ? d.path("activeteam").asInt(0) : d.path("active_team").asInt(0);
        int activeTime = d.has("activeteam_time_remaining") ? d.path("activeteam_time_remaining").asInt(0)
                : d.path("active_team_time_remaining").asInt(0);
        int radBonus = d.has("radiant_bonus_time") ? d.path("radiant_bonus_time").asInt(DEFAULT_BONUS_TIME)
                : d.path("team2").path("bonus_time").asInt(DEFAULT_BONUS_TIME);
        int direBonus = d.has("dire_bonus_time") ? d.path("dire_bonus_time").asInt(DEFAULT_BONUS_TIME)
                : d.path("team3").path("bonus_time").asInt(DEFAULT_BONUS_TIME);

        String state;
        if (activeTeam == 2 || activeTeam == 3) state = "HERO_SELECTION";
        else if (clockTime < 0) state = "PRE_GAME";
        else if (clockTime > 0) state = "GAME_IN_PROGRESS";
        else state = "HERO_SELECTION";

        DraftPayload.DraftData data = new DraftPayload.DraftData(activeTeam, activeTime, radBonus, direBonus,
                new DraftPayload.TeamData(heroes(d.path("team2"), "pick", 5), heroes(d.path("team2"), "ban", 7)),
                new DraftPayload.TeamData(heroes(d.path("team3"), "pick", 5), heroes(d.path("team3"), "ban", 7)));
        return new DraftPayload(new DraftPayload.MatchInfo(state, clockTime), data);
    }

    /** Понимает плоский формат GSI (pick0_id / pick0_class) и массивы pick[] / ban[]. */
    private List<DraftPayload.HeroDto> heroes(JsonNode team, String kind, int max) {
        List<DraftPayload.HeroDto> list = new ArrayList<>();
        JsonNode arr = team.path(kind);
        if (arr.isArray()) {
            for (JsonNode n : arr) addHero(list, n.asInt(0), "");
            return list;
        }
        for (int i = 0; i < max; i++) {
            addHero(list, team.path(kind + i + "_id").asInt(0), team.path(kind + i + "_class").asText(""));
        }
        return list;
    }

    private void addHero(List<DraftPayload.HeroDto> list, int id, String cls) {
        String pre = "npc_dota_hero_";
        String slug = cls != null && cls.startsWith(pre) ? cls.substring(pre.length()) : HERO_SLUGS.get(id);
        if (slug != null && !slug.isEmpty()) list.add(new DraftPayload.HeroDto(slug, slug));
    }
}
