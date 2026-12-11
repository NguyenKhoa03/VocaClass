package vn.vocaclass.server.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class VocabularyDao {
    public List<Map<String, Object>> search(String query, int limit) throws SQLException {
        return search(query, "", limit);
    }

    public List<Map<String, Object>> search(String query, String cefrLevel, int limit) throws SQLException {
        String needle = query == null ? "" : query.trim();
        String cefr = cefrLevel == null ? "" : cefrLevel.trim().toUpperCase(Locale.ROOT);
        String sql = "SELECT v.vocabulary_id,v.word,v.ipa,v.part_of_speech,v.cefr_level,v.meaning_vi,v.example_en,v.example_vi,v.difficulty,c.name AS category "
                + "FROM vocabulary v JOIN categories c ON c.category_id=v.category_id WHERE v.status='ACTIVE' "
                + "AND (?='' OR v.word LIKE ? OR v.meaning_vi LIKE ?) "
                + "AND (?='' OR CONCAT(';',REPLACE(COALESCE(v.cefr_level,''),' ',''),';') LIKE ?) "
                + "ORDER BY v.word LIMIT ?";
        try (Connection connection = Database.open(); PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, needle);
            statement.setString(2, "%" + needle + "%");
            statement.setString(3, "%" + needle + "%");
            statement.setString(4, cefr);
            statement.setString(5, "%;" + cefr + ";%");
            statement.setInt(6, Math.max(1, Math.min(200, limit)));
            try (ResultSet result = statement.executeQuery()) {
                List<Map<String, Object>> rows = new ArrayList<>();
                while (result.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("vocabularyId", result.getLong("vocabulary_id"));
                    row.put("word", result.getString("word"));
                    row.put("ipa", result.getString("ipa"));
                    row.put("partOfSpeech", result.getString("part_of_speech"));
                    row.put("cefrLevel", result.getString("cefr_level"));
                    row.put("meaningVi", result.getString("meaning_vi"));
                    row.put("exampleEn", result.getString("example_en"));
                    row.put("exampleVi", result.getString("example_vi"));
                    row.put("difficulty", result.getString("difficulty"));
                    row.put("category", result.getString("category"));
                    rows.add(row);
                }
                return rows;
            }
        }
    }

    public List<Map<String, Object>> findExactWords(List<String> words) throws SQLException {
        if (words == null || words.isEmpty()) return List.of();
        List<String> normalized = words.stream().filter(word -> word != null && !word.isBlank())
                .map(word -> word.trim().toLowerCase(Locale.ROOT)).distinct().limit(20).toList();
        if (normalized.isEmpty()) return List.of();
        String placeholders = String.join(",", Collections.nCopies(normalized.size(), "?"));
        String sql = "SELECT v.vocabulary_id,v.word,v.ipa,v.part_of_speech,v.cefr_level,v.meaning_vi,v.example_en,v.example_vi,v.difficulty,c.name AS category "
                + "FROM vocabulary v JOIN categories c ON c.category_id=v.category_id WHERE v.status='ACTIVE' "
                + "AND LOWER(v.word) IN (" + placeholders + ") ORDER BY FIELD(LOWER(v.word)," + placeholders + ")";
        try (Connection connection = Database.open(); PreparedStatement statement = connection.prepareStatement(sql)) {
            int index = 1;
            for (String word : normalized) statement.setString(index++, word);
            for (String word : normalized) statement.setString(index++, word);
            try (ResultSet result = statement.executeQuery()) {
                List<Map<String, Object>> rows = new ArrayList<>();
                while (result.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("vocabularyId", result.getLong("vocabulary_id"));
                    row.put("word", result.getString("word"));
                    row.put("ipa", result.getString("ipa"));
                    row.put("partOfSpeech", result.getString("part_of_speech"));
                    row.put("cefrLevel", result.getString("cefr_level"));
                    row.put("meaningVi", result.getString("meaning_vi"));
                    row.put("exampleEn", result.getString("example_en"));
                    row.put("exampleVi", result.getString("example_vi"));
                    row.put("difficulty", result.getString("difficulty"));
                    row.put("category", result.getString("category"));
                    rows.add(row);
                }
                return rows;
            }
        }
    }
}
