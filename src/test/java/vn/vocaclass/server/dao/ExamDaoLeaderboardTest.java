package vn.vocaclass.server.dao;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ExamDaoLeaderboardTest {
    @Test
    void ranksHigherNumericScoresFirst() {
        List<Map<String, Object>> ranked = ExamDao.rankEntries(List.of(
                entry(1, 0, "2026-12-15T10:00:00Z"),
                entry(2, 100, "2026-12-15T10:02:00Z"),
                entry(3, 90, "2026-12-15T10:01:00Z")));

        assertEquals(List.of(100, 90, 0), ranked.stream().map(row -> (Integer) row.get("score")).toList());
        assertEquals(List.of(1, 2, 3), ranked.stream().map(row -> (Integer) row.get("rank")).toList());
    }

    @Test
    void breaksEqualScoresByCompletionTimeThenStableUserId() {
        List<Map<String, Object>> ranked = ExamDao.rankEntries(List.of(
                entry(8, 75, "2026-12-15T10:01:00Z"),
                entry(9, 75, "2026-12-15T10:01:00Z"),
                entry(5, 75, "2026-12-15T10:00:00Z")));

        assertEquals(List.of(5L, 8L, 9L), ranked.stream().map(row -> (Long) row.get("userId")).toList());
        assertEquals(List.of(1, 2, 3), ranked.stream().map(row -> (Integer) row.get("rank")).toList());
    }

    private static ExamDao.LeaderboardEntry entry(long userId, int score, String completedAt) {
        return new ExamDao.LeaderboardEntry(userId, "user" + userId, "User " + userId, score,
                Instant.parse(completedAt));
    }
}
