package com.sue.overlay.repository;

import com.sue.overlay.persistence.entity.Layout;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LayoutRepository extends JpaRepository<Layout, UUID> {
    Optional<Layout> findFirstByActiveTrue();
    List<Layout> findByActiveTrue();
    boolean existsByName(String name);
}
