package com.sue.overlay.controller;

import com.sue.overlay.persistence.entity.GameSnapshot;
import com.sue.overlay.repository.GameSnapshotRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/snapshots")
public class GameSnapshotController {

    private final GameSnapshotRepository repository;

    public GameSnapshotController(GameSnapshotRepository repository) {
        this.repository = repository;
    }

    @GetMapping("/latest")
    public List<GameSnapshot> latest(@RequestParam(defaultValue = "10") int n) {
        return repository.findLatestSnapshots(PageRequest.of(0, n));
    }

    @GetMapping("/after/{clockTime}")
    public List<GameSnapshot> after(@PathVariable int clockTime) {
        return repository.findSnapshotsAfterClockTime(clockTime);
    }

    @GetMapping("/between")
    public List<GameSnapshot> between(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to) {
        return repository.findByCapturedAtBetween(from, to);
    }

    @GetMapping("/night")
    public List<GameSnapshot> night() {
        return repository.findByDaytimeIsFalse();
    }

    @GetMapping("/stats")
    public Map<String, Object> stats() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", repository.count());
        result.put("maxClockTime", repository.findMaxClockTime());
        result.put("avgForRadiant", repository.findAverageClockTimeByWinTeam("radiant"));
        result.put("avgForDire", repository.findAverageClockTimeByWinTeam("dire"));
        return result;
    }

    @GetMapping("/by-team")
    public List<GameSnapshot> byTeamNative(@RequestParam String team) {
        return repository.findSnapshotsByWinTeamNative(team);
    }
}