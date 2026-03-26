package com.werewolf.ai;

import com.werewolf.engine.model.*;
import org.json.JSONObject;
import org.json.JSONException;

public class AIDecisionEngine {
    private final LLMClient llmClient;
    private final PromptBuilder promptBuilder;

    public AIDecisionEngine(LLMClient llmClient, PromptBuilder promptBuilder) {
        this.llmClient = llmClient;
        this.promptBuilder = promptBuilder;
    }

    public SpeechResult generateSpeech(AIPersona persona, Player player, GameState state,
                                        String conversationHistory, String secretInfo) {
        String systemPrompt = "你是狼人杀游戏中的玩家，不要暴露你是AI。";
        String userPrompt = promptBuilder.buildSpeechPrompt(persona, player, state, conversationHistory, secretInfo);
        try {
            String content = llmClient.chat(systemPrompt, userPrompt);
            return new SpeechResult(content, 0);
        } catch (LLMException e) {
            return new SpeechResult("我...我想想该怎么说...", 0);
        }
    }

    public NightDecision makeNightDecision(String roleType, AIPersona persona, Player player,
                                            GameState state, String secretInfo) {
        String systemPrompt = "你是狼人杀游戏中的玩家，输出JSON格式决策。";
        String userPrompt = promptBuilder.buildNightPrompt(roleType, persona, player, state, secretInfo);
        try {
            String response = llmClient.chat(systemPrompt, userPrompt);
            JSONObject json = parseJson(response);
            int target = json.optInt("target", -1);
            String reason = json.optString("reason", "");
            String action = json.optString("action", "");
            return new NightDecision(target, reason, action);
        } catch (Exception e) {
            return new NightDecision(getRandomAliveTarget(state, player), "随机选择", "");
        }
    }

    public int decideVote(AIPersona persona, Player player, GameState state, String conversationHistory) {
        String systemPrompt = "你是狼人杀游戏中的玩家，现在是投票阶段。输出JSON格式投票决策。不要暴露你是AI。";
        String alivePlayers = formatAlivePlayers(state, player);
        String userPrompt = "你是" + persona.getName() + persona.getEmoji() +
            "，性格：" + persona.getPersonality().getTrait() +
            "，说话风格：" + persona.getPersonality().getSpeechStyle() +
            "\n你的身份：" + player.getRole().getDisplayName() +
            "（" + player.getCamp() + "阵营）" +
            "\n第" + state.getCurrentRound() + "轮投票" +
            "\n存活玩家：" + alivePlayers +
            "\n本轮发言：\n" + (conversationHistory != null ? conversationHistory : "暂无") +
            "\n\n请分析局势，选出你认为最可疑的玩家投票出局。" +
            "输出JSON：{\"target\": N, \"reason\": \"...\"}" +
            "\ntarget必须是存活玩家编号之一，不能投自己。";
        try {
            String response = llmClient.chat(systemPrompt, userPrompt);
            JSONObject json = parseJson(response);
            int target = json.optInt("target", -1);
            // 验证目标有效性
            if (target > 0 && isValidVoteTarget(state, player, target)) {
                return target;
            }
        } catch (Exception e) {
            // LLM 失败时回退到随机
        }
        return getRandomAliveTarget(state, player);
    }

    private boolean isValidVoteTarget(GameState state, Player self, int targetIndex) {
        if (targetIndex == self.getPlayerIndex()) return false;
        for (Player p : state.getAlivePlayers()) {
            if (p.getPlayerIndex() == targetIndex) return true;
        }
        return false;
    }

    private String formatAlivePlayers(GameState state, Player self) {
        StringBuilder sb = new StringBuilder();
        for (Player p : state.getAlivePlayers()) {
            if (p.getPlayerIndex() == self.getPlayerIndex()) continue;
            sb.append(p.getPlayerIndex()).append("号 ");
        }
        return sb.toString().trim();
    }

    private JSONObject parseJson(String response) throws JSONException {
        int start = response.indexOf('{');
        int end = response.lastIndexOf('}');
        if (start >= 0 && end > start) {
            return new JSONObject(response.substring(start, end + 1));
        }
        throw new JSONException("No JSON found in response");
    }

    private int getRandomAliveTarget(GameState state, Player self) {
        var alive = state.getAlivePlayers();
        if (alive.size() <= 1) return -1;
        Player target;
        do {
            target = alive.get((int)(Math.random() * alive.size()));
        } while (target.getPlayerIndex() == self.getPlayerIndex());
        return target.getPlayerIndex();
    }

    public static class SpeechResult {
        private final String content;
        private final int tokensUsed;

        public SpeechResult(String content, int tokensUsed) {
            this.content = content;
            this.tokensUsed = tokensUsed;
        }

        public String getContent() { return content; }
        public int getTokensUsed() { return tokensUsed; }
    }

    public static class NightDecision {
        private final int targetIndex;
        private final String reason;
        private final String action;

        public NightDecision(int targetIndex, String reason, String action) {
            this.targetIndex = targetIndex;
            this.reason = reason;
            this.action = action;
        }

        public int getTargetIndex() { return targetIndex; }
        public String getReason() { return reason; }
        public String getAction() { return action; }
    }
}
