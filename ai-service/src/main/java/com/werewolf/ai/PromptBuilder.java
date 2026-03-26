package com.werewolf.ai;

import com.werewolf.engine.model.*;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Map;
import java.util.HashMap;

/**
 * Prompt 构建器
 * 支持 {{variable}} 和 {variable} 两种模板格式
 * 模板通过 loadTemplate 或 loadFromStream 传入
 */
public class PromptBuilder {

    private final Map<String, String> templates = new HashMap<>();

    public void loadTemplate(String name, String templateContent) {
        templates.put(name, templateContent);
    }

    /**
     * 从 InputStream 加载模板（可由 Android Context.getAssets().open() 传入）
     */
    public void loadFromStream(String name, InputStream inputStream) {
        try {
            BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append("\n");
            }
            reader.close();
            templates.put(name, sb.toString());
        } catch (Exception e) {
            templates.put(name, getDefaultTemplate(name));
        }
    }

    public String buildSpeechPrompt(AIPersona persona, Player player, GameState state,
                                     String conversationHistory, String secretInfo) {
        Map<String, String> vars = new HashMap<>();
        vars.put("persona_name", persona.getName());
        vars.put("persona_emoji", persona.getEmoji());
        vars.put("persona_trait", persona.getPersonality().getTrait());
        vars.put("persona_speech_style", persona.getPersonality().getSpeechStyle());
        vars.put("role_identity", player.getRole().getDisplayName());
        vars.put("camp", "wolf".equals(player.getCamp()) ? "狼人阵营" : "好人阵营");
        vars.put("round", String.valueOf(state.getCurrentRound()));
        vars.put("phase", state.getCurrentPhase().name());
        vars.put("alive_players", formatAlivePlayers(state));
        vars.put("dead_players", formatDeadPlayers(state));
        vars.put("speech_history", conversationHistory != null ? conversationHistory : "暂无");
        vars.put("secret_info", secretInfo);
        vars.put("wolf_teammates", getWolfTeammates(player, state));
        vars.put("seer_results", "暂无");
        vars.put("player_status", player.isAlive() ? "存活" : "即将被投票");
        return render(templates.get("speech_generation"), vars);
    }

    public String buildNightPrompt(String roleType, AIPersona persona, Player player,
                                    GameState state, String secretInfo) {
        Map<String, String> vars = new HashMap<>();
        vars.put("persona_name", persona.getName());
        vars.put("persona_emoji", persona.getEmoji());
        vars.put("persona_trait", persona.getPersonality().getTrait());
        vars.put("persona_speech_style", persona.getPersonality().getSpeechStyle());
        vars.put("round", String.valueOf(state.getCurrentRound()));
        vars.put("alive_players", formatAlivePlayers(state));
        vars.put("dead_players", formatDeadPlayers(state));
        vars.put("secret_info", secretInfo);

        // 角色特有变量
        switch (roleType) {
            case "wolf":
                vars.put("wolf_teammates", getWolfTeammates(player, state));
                vars.put("previous_kills", state.getWolfKillTarget() != null ?
                    state.getWolfKillTarget() + "号" : "无");
                vars.put("day_discussion_summary", "暂无");
                vars.put("vote_history", "暂无");
                break;
            case "seer":
                vars.put("checked_players", "暂无");
                vars.put("day_discussion_summary", "暂无");
                vars.put("vote_history", "暂无");
                break;
            case "witch":
                vars.put("antidote_status", state.isWitchSaveUsed() ? "已用" : "可用");
                vars.put("poison_status", state.isWitchPoisonUsed() ? "已用" : "可用");
                vars.put("tonight_victim", state.getWolfKillTarget() != null ?
                    state.getWolfKillTarget() + "号" : "无人被击杀");
                vars.put("day_discussion_summary", "暂无");
                vars.put("vote_history", "暂无");
                break;
            case "guard":
                vars.put("last_protected", state.getGuardLastTarget() != null ?
                    state.getGuardLastTarget() + "号" : "无");
                vars.put("day_discussion_summary", "暂无");
                vars.put("vote_history", "暂无");
                break;
        }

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
            String value = entry.getValue() != null ? entry.getValue() : "";
            // 支持 {{var}} 和 {var} 两种格式
            result = result.replace("{{" + entry.getKey() + "}}", value);
            result = result.replace("{" + entry.getKey() + "}", value);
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

    private String formatDeadPlayers(GameState state) {
        StringBuilder sb = new StringBuilder();
        for (Player p : state.getPlayers()) {
            if (!p.isAlive()) {
                sb.append(p.getPlayerIndex()).append("号").append(" ");
            }
        }
        return sb.length() > 0 ? sb.toString().trim() : "无";
    }

    private String getWolfTeammates(Player self, GameState state) {
        if (!"wolf".equals(self.getCamp())) return "无";
        StringBuilder sb = new StringBuilder();
        for (Player p : state.getAliveWolves()) {
            if (p.getPlayerIndex() != self.getPlayerIndex()) {
                sb.append(p.getPlayerIndex()).append("号 ");
            }
        }
        return sb.length() > 0 ? sb.toString().trim() : "无队友";
    }

    private String getDefaultTemplate(String name) {
        switch (name) {
            case "speech_generation":
                return "你是{{persona_name}}{{persona_emoji}}，性格：{{persona_trait}}，风格：{{persona_speech_style}}。" +
                    "身份：{{role_identity}}（{{camp}}）。第{{round}}轮。存活：{{alive_players}}。" +
                    "秘密：{{secret_info}}。请发言（50-200字）：";
            case "night_wolf":
                return "你是狼人{{persona_name}}。存活：{{alive_players}}。狼队友：{{wolf_teammates}}。" +
                    "请输出JSON：{\"target\": N, \"reason\": \"...\"}";
            case "night_seer":
                return "你是预言家{{persona_name}}。存活：{{alive_players}}。" +
                    "请输出JSON：{\"target\": N, \"reason\": \"...\"}";
            case "night_witch":
                return "你是女巫{{persona_name}}。解药：{{antidote_status}}，毒药：{{poison_status}}。" +
                    "被刀：{{tonight_victim}}。请输出JSON：{\"action\":\"save/poison/skip\",\"target\":N,\"reason\":\"...\"}";
            case "night_guard":
                return "你是守卫{{persona_name}}。存活：{{alive_players}}。上轮守：{{last_protected}}。" +
                    "请输出JSON：{\"target\": N, \"reason\": \"...\"}";
            default:
                return "";
        }
    }
}
