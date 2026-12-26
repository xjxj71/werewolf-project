package com.werewolf.ai;

import com.werewolf.engine.model.*;
import org.json.JSONObject;
import org.json.JSONException;

/**
 * AI 决策引擎 — 所有方法异常安全，失败时返回降级结果
 */
public class AIDecisionEngine {
    private final LLMClient llmClient;
    private final PromptBuilder promptBuilder;

    public AIDecisionEngine(LLMClient llmClient, PromptBuilder promptBuilder) {
        this.llmClient = llmClient;
        this.promptBuilder = promptBuilder;
    }

    public SpeechResult generateSpeech(AIPersona persona, Player player, GameState state,
                                        String conversationHistory, String secretInfo) {
        try {
            String systemPrompt = "你是狼人杀游戏中的玩家，不要暴露你是AI。";
            String userPrompt = promptBuilder.buildSpeechPrompt(persona, player, state, conversationHistory, secretInfo);
            String content = llmClient.chat(systemPrompt, userPrompt);
            return new SpeechResult(content, 0);
        } catch (Exception e) {
            // 任何异常都返回降级发言
            return new SpeechResult(getFallbackSpeech(persona), 0);
        }
    }

    public NightDecision makeNightDecision(String roleType, AIPersona persona, Player player,
                                            GameState state, String secretInfo, String conversationHistory) {
        try {
            String systemPrompt = "你是狼人杀游戏中的玩家，输出JSON格式决策。";
            String userPrompt = promptBuilder.buildNightPrompt(
                roleType, persona, player, state, secretInfo, conversationHistory);
            String response = llmClient.chat(systemPrompt, userPrompt);
            JSONObject json = parseJson(response);
            int target = json.optInt("target", -1);
            String reason = json.optString("reason", "");
            String action = json.optString("action", "");
            return new NightDecision(target, reason, action);
        } catch (Exception e) {
            // 明确标记失败：调用方（女巫等）需要据此走降级逻辑，不能当成"有效决策"
            return new NightDecision(-1, "LLM 调用失败", "error");
        }
    }

    public int decideVote(AIPersona persona, Player player, GameState state, String conversationHistory) {
        try {
            String systemPrompt = "你是狼人杀游戏中的玩家，现在是投票阶段。输出JSON格式投票决策。不要暴露你是AI。";
            String alivePlayers = formatAlivePlayers(state, player);
            String userPrompt = "你是" + safeName(persona) + safeEmoji(persona) +
                "，性格：" + safeTrait(persona) +
                "，说话风格：" + safeSpeechStyle(persona) +
                "\n你的身份：" + player.getRole().getDisplayName() +
                "（" + player.getCamp() + "阵营）" +
                "\n第" + state.getCurrentRound() + "轮投票" +
                "\n存活玩家：" + alivePlayers +
                "\n本轮发言：\n" + (conversationHistory != null ? conversationHistory : "暂无") +
                "\n\n请分析局势，选出你认为最可疑的玩家投票出局。" +
                "输出JSON：{\"target\": N, \"reason\": \"...\"}" +
                "\ntarget必须是存活玩家编号之一，不能投自己。";
            String response = llmClient.chat(systemPrompt, userPrompt);
            JSONObject json = parseJson(response);
            int target = json.optInt("target", -1);
            if (target > 0 && isValidVoteTarget(state, player, target)) {
                return target;
            }
        } catch (Exception e) {
            // 降级到随机
        }
        return getRandomAliveTarget(state, player);
    }

    // ========== 安全访问辅助 ==========

    private String safeName(AIPersona p) { return p != null && p.getName() != null ? p.getName() : "玩家"; }
    private String safeEmoji(AIPersona p) { return p != null && p.getEmoji() != null ? p.getEmoji() : ""; }
    private String safeTrait(AIPersona p) { return p != null && p.getPersonality() != null ? p.getPersonality().getTrait() : "普通"; }
    private String safeSpeechStyle(AIPersona p) { return p != null && p.getPersonality() != null ? p.getPersonality().getSpeechStyle() : "正常"; }

    private String getFallbackSpeech(AIPersona persona) {
        String[] fallbacks = {
            "嗯...让我想想...",
            "我觉得现在信息还不够，再看看吧。",
            "大家继续发言，我先观察一下。",
            "这个嘛...不好说啊。",
            "我觉得要仔细分析一下投票记录。",
            "我暂时没有特别怀疑的人。"
        };
        return fallbacks[(int)(Math.random() * fallbacks.length)];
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
        if (response == null) throw new JSONException("Empty response");

        // 1) 优先解析 ```json ... ```（或 ``` ... ```）代码块里的 JSON
        int fenceIdx = response.indexOf("```");
        while (fenceIdx >= 0) {
            int nextFence = response.indexOf("```", fenceIdx + 3);
            if (nextFence < 0) break;
            String block = response.substring(fenceIdx + 3, nextFence).trim();
            if (block.startsWith("json")) block = block.substring(4).trim();
            JSONObject parsed = tryParseFirstObject(block);
            if (parsed != null) return parsed;
            fenceIdx = response.indexOf("```", nextFence + 3);
        }

        // 2) 兜底：在整段回复里找第一个括号配对的合法 JSON 对象
        //    （不能用 lastIndexOf('{') —— 含嵌套对象时会截到内层对象导致解析失败）
        JSONObject parsed = tryParseFirstObject(response);
        if (parsed != null) return parsed;
        throw new JSONException("No JSON found in response");
    }

    /**
     * 从文本中提取第一个语法合法、括号平衡的 JSON 对象
     */
    private JSONObject tryParseFirstObject(String text) {
        if (text == null) return null;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) != '{') continue;
            int depth = 0;
            boolean inString = false;
            boolean escaped = false;
            for (int j = i; j < text.length(); j++) {
                char c = text.charAt(j);
                if (inString) {
                    if (escaped) escaped = false;
                    else if (c == '\\') escaped = true;
                    else if (c == '"') inString = false;
                    continue;
                }
                if (c == '"') {
                    inString = true;
                } else if (c == '{') {
                    depth++;
                } else if (c == '}') {
                    depth--;
                    if (depth == 0) {
                        try {
                            return new JSONObject(text.substring(i, j + 1));
                        } catch (Exception e) {
                            break; // 该起点不是合法 JSON，换下一个 '{'
                        }
                    }
                }
            }
        }
        return null;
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

    // ========== 结果类 ==========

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
