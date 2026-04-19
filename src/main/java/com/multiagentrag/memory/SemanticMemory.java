package com.multiagentrag.memory;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.sql.*;
import java.util.*;

/**
 * Semantic memory: a lightweight SQLite store for extracted entities and facts.
 * Populated by MemoryConsolidatorNode after each successful Q&A.
 * Used to enrich retrieval context in future sessions.
 *
 * Schema:
 *   facts(id, entity, fact, source_query, created_at)
 */
@Component
public class SemanticMemory {

    @Value("${oracle.sqlite.db-path}")
    private String dbPath;

    private Connection connection;

    @PostConstruct
    public void init() throws SQLException {
        connection = DriverManager.getConnection("jdbc:sqlite:" + dbPath);
        createSchema();
    }

    private void createSchema() throws SQLException {
        try (Statement stmt = connection.createStatement()) {
            stmt.execute("""
                    CREATE TABLE IF NOT EXISTS facts (
                        id          TEXT PRIMARY KEY,
                        entity      TEXT NOT NULL,
                        fact        TEXT NOT NULL,
                        source_query TEXT,
                        created_at  TEXT DEFAULT (datetime('now'))
                    )
                    """);
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_facts_entity ON facts(entity)");
        }
    }

    /**
     * Stores a fact about an entity, extracted from a successful answer.
     */
    public void storeFact(String entity, String fact, String sourceQuery) throws SQLException {
        String id = UUID.randomUUID().toString();
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT OR REPLACE INTO facts(id, entity, fact, source_query) VALUES(?,?,?,?)")) {
            ps.setString(1, id);
            ps.setString(2, entity);
            ps.setString(3, fact);
            ps.setString(4, sourceQuery);
            ps.executeUpdate();
        }
    }

    /**
     * Retrieves all known facts about a given entity.
     */
    public List<Map<String, String>> getFacts(String entity) throws SQLException {
        List<Map<String, String>> facts = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT entity, fact, source_query FROM facts WHERE entity LIKE ? LIMIT 20")) {
            ps.setString(1, "%" + entity + "%");
            ResultSet rs = ps.executeQuery();
            while (rs.next()) {
                facts.add(Map.of(
                        "entity", rs.getString("entity"),
                        "fact", rs.getString("fact"),
                        "sourceQuery", rs.getString("source_query")
                ));
            }
        }
        return facts;
    }

    /**
     * Returns a plain-text summary of all stored facts, suitable for injecting into prompts.
     */
    public String getAllFactsAsContext() throws SQLException {
        StringBuilder sb = new StringBuilder();
        try (Statement stmt = connection.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT entity, fact FROM facts ORDER BY created_at DESC LIMIT 50")) {
            while (rs.next()) {
                sb.append("- ").append(rs.getString("entity"))
                  .append(": ").append(rs.getString("fact")).append("\n");
            }
        }
        return sb.toString();
    }

    public void clearAll() throws SQLException {
        try (Statement stmt = connection.createStatement()) {
            stmt.execute("DELETE FROM facts");
        }
    }
}
