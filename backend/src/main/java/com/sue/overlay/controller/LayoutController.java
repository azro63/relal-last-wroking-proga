package com.sue.overlay.controller;

import com.sue.overlay.persistence.entity.Layout;
import com.sue.overlay.repository.LayoutRepository;
import com.sue.overlay.service.LiveStateService;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/layouts")
public class LayoutController {

    public record LayoutDto(UUID id, String name, boolean active, String json) {}
    public record LayoutRequest(String name, String json) {}

    private final LayoutRepository repository;
    private final LiveStateService liveState;

    public LayoutController(LayoutRepository repository, LiveStateService liveState) {
        this.repository = repository;
        this.liveState = liveState;
    }

    private static LayoutDto dto(Layout l, boolean withJson) {
        return new LayoutDto(l.getId(), l.getName(), l.isActive(), withJson ? l.getJson() : null);
    }

    private Layout find(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @GetMapping
    public List<LayoutDto> list() {
        return repository.findAll().stream().map(l -> dto(l, false)).toList();
    }

    @GetMapping("/active")
    public LayoutDto active() {
        return repository.findFirstByActiveTrue().map(l -> dto(l, true))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @GetMapping("/{id}")
    public LayoutDto get(@PathVariable UUID id) {
        return dto(find(id), true);
    }

    @PostMapping
    public LayoutDto create(@RequestBody LayoutRequest req) {
        if (req.name() == null || req.name().isBlank())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "name is required");
        if (repository.existsByName(req.name()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Раскладка с таким именем уже есть");
        Layout l = new Layout();
        l.setName(req.name());
        l.setJson(req.json());
        return dto(repository.save(l), true);
    }

    @PutMapping("/{id}")
    @Transactional
    public LayoutDto update(@PathVariable UUID id, @RequestBody LayoutRequest req) {
        Layout l = find(id);
        if (req.name() != null && !req.name().isBlank()) l.setName(req.name());
        if (req.json() != null) l.setJson(req.json());
        Layout saved = repository.save(l);
        if (saved.isActive()) liveState.publish("layout-changed", Map.of("id", saved.getId()));
        return dto(saved, true);
    }

    @PostMapping("/{id}/activate")
    @Transactional
    public LayoutDto activate(@PathVariable UUID id) {
        Layout target = find(id);
        repository.findByActiveTrue().forEach(l -> l.setActive(false));
        target.setActive(true);
        repository.save(target);
        liveState.publish("layout-changed", Map.of("id", id));
        return dto(target, true);
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable UUID id) {
        repository.delete(find(id));
    }
}
