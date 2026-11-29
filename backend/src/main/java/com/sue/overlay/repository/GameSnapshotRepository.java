package com.sue.overlay.repository;

import com.sue.overlay.persistence.entity.GameSnapshot;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface GameSnapshotRepository extends JpaRepository<GameSnapshot, Long> {

    List<GameSnapshot> findByClockTimeGreaterThan(int clockTime);

    List<GameSnapshot> findByCapturedAtBetween(LocalDateTime from, LocalDateTime to);

    List<GameSnapshot> findByDaytimeIsFalse();

    List<GameSnapshot> findByWinTeam(String winTeam);

    @Query("SELECT gs FROM GameSnapshot gs ORDER BY gs.capturedAt DESC")
    List<GameSnapshot> findLatestSnapshots(Pageable pageable);

    @Query("SELECT AVG(gs.clockTime) FROM GameSnapshot gs WHERE gs.winTeam = :winTeam")
    Double findAverageClockTimeByWinTeam(@Param("winTeam") String winTeam);

    @Query("SELECT gs FROM GameSnapshot gs WHERE gs.clockTime > :minClockTime ORDER BY gs.clockTime")
    List<GameSnapshot> findSnapshotsAfterClockTime(@Param("minClockTime") int minClockTime);

    @Query("SELECT MAX(gs.clockTime) FROM GameSnapshot gs")
    Integer findMaxClockTime();

    @Query(value = "SELECT * FROM game_snapshots WHERE win_team = ?1 ORDER BY captured_at DESC",
            nativeQuery = true)
    List<GameSnapshot> findSnapshotsByWinTeamNative(String winTeam);
}