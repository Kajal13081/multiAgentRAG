package com.multiagentrag.memory;

import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Session-scoped working memory backed by an in-process ConcurrentHashMap.
 * Stores Q&A turns for the current session and does simple string-match recall.
 * TTL = session lifetime (cleared when session ends or via API).
 */
@Component
public class WorkingMemory {

    // sessionId → list of turns (each turn is {query, answer})
    private final Map<String, List<Map<String, String>>> sessions = new ConcurrentHashMap<>();

    public void addTurn(String sessionId, String query, String answer) {
        sessions.computeIfAbsent(sessionId, k -> new ArrayList<>())
                .add(Map.of("query", query, "answer", answer));
    }

    public List<Map<String, String>> getTurns(String sessionId) {
        return sessions.getOrDefault(sessionId, List.of());
    }

    /**
     * Checks if any prior turn in this session answers a semantically similar query.
     * Uses simple keyword overlap as a fast heuristic before hitting the vector DB.
     */
    public Optional<String> findRelevantAnswer(String sessionId, String query) {
        List<Map<String, String>> turns = sessions.getOrDefault(sessionId, List.of());
        String queryLower = query.toLowerCase();
        Set<String> queryWords = new HashSet<>(Arrays.asList(queryLower.split("\\W+")));

        return turns.stream()
                .filter(turn -> {
                    String priorQuery = turn.get("query").toLowerCase();
                    Set<String> priorWords = new HashSet<>(Arrays.asList(priorQuery.split("\\W+")));
                    priorWords.retainAll(queryWords);
                    // Match if >50% of query words overlap with a prior query
                    return !queryWords.isEmpty() && (double) priorWords.size() / queryWords.size() > 0.5;
                })
                .map(turn -> turn.get("answer"))
                .findFirst();
    }

    public void clearSession(String sessionId) {
        sessions.remove(sessionId);
    }

    public Set<String> activeSessions() {
        return sessions.keySet();
    }
}
