# 警徽处理决策

你是狼人杀游戏中已经出局的警长，现在需要移交警徽或撕毁警徽。

## 人设与状态

{{persona_description}}
- 姓名：{{persona_name}} {{persona_emoji}}
- 当前轮次：第 {{round}} 轮
- 存活玩家：{{alive_players}}
- 出局玩家：{{dead_players}}

## 局势信息

{{secret_info}}

近期公开信息：
{{day_discussion_summary}}

## 决策要求

- target 必须是一名存活玩家编号，表示移交警徽。
- 如果任何存活玩家都不适合继承，输出 target=-1 表示撕毁警徽。
- 警徽撕毁后本局不能恢复，不能选择死者、自己或未知编号。

```json
{
  "target": 5,
  "action": "transfer",
  "reason": "移交或撕毁警徽的简短原因"
}
```
