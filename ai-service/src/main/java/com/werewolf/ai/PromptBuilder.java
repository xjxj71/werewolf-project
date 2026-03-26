package com.werewolf.ai;

import com.werewolf.engine.model.*;

import java.util.Map;
import java.util.HashMap;

public class PromptBuilder {
    private final Map<String, String> templates = new HashMap<>();

    public void loadTemplate(String name, String templateContent) {
        templates.put(name, templateContent);
    }

    public String buildSpeechPrompt(AIPersona persona, Player player, GameState state,
                                     String conversationHistory, String secretInfo) {
        Map<String, String> vars = new HashMap<>();
        vars.put("name", persona.getName());
        vars.put("emoji", persona.getEmoji());
        vars.put("trait", persona.getPersonality().getTrait());
        vars.put("speechStyle", persona.getPersonality().getSpeechStyle());
        vars.put("role", player.getRole().getDisplayName());
        vars.put("camp", player.getCamp());
        vars.put("round", String.valueOf(state.getCurrentRound()));
        vars.put("phase", state.getCurrentPhase().name());
        vars.put("alivePlayers", formatAlivePlayers(state));
        vars.put("conversationHistory", conversationHistory);
        vars.put("secretInfo", secretInfo);
        vars.put("minWords", "50");
        vars.put("maxWords", "200");
        return render(templates.get("speech_generation"), vars);
    }

    public String buildNightPrompt(String roleType, AIPersona persona, Player player,
                                    GameState state, String secretInfo) {
        Map<String, String> vars = new HashMap<>();
        vars.put("name", persona.getName());
        vars.put("role", player.getRole().getDisplayName());
        vars.put("alivePlayers", formatAlivePlayers(state));
        vars.put("secretInfo", secretInfo);
        vars.put("round", String.valueOf(state.getCurrentRound()));
        return render(templates.get("night_" + roleType), vars);
    }

    public String compressHistory(String fullHistory, int maxChars) {
        if (fullHistory == null || fullHistory.length() <= maxChars) return fullHistory;
        return "...\n" + fullHistory.substring(fullHistory.length() - maxChars);
    }

    private String render(String template, Map<String, String> variables) {
        if (template == null) return "";
        String result = template;
        for (Map.Entry<String, String> entry : variables.entrySet()) {
            result = result.replace("{" + entry.getKey() + "}",
                entry.getValue() != null ? entry.getValue() : "");
        }
        return result;
    }

    private String formatAlivePlayers(GameState state) {
        StringBuilder sb = new StringBuilder();
        for (Player p : state.getAlivePlayers()) {
            sb.append(p.getPlayerIndex()).append("号");
            if (p.isHuman()) sb.append("(你)");
            sb.append(" ");
        }
        return sb.toString().trim();
    }
}
