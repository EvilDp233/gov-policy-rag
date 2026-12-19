from __future__ import annotations

import re
from typing import Dict, List, Optional, Tuple

from app.schemas.models import AuthContext, HistoryTurn

_GREETING_EXACT = {
    "你好", "您好", "hi", "hello", "hey", "哈喽", "嗨", "早上好", "上午好", "中午好",
    "下午好", "晚上好", "在吗", "在不在", "你好呀", "您好呀", "谢谢", "感谢", "多谢",
    "好的", "明白", "收到", "ok", "okay", "再见", "拜拜",
}

_CAPABILITY_PATTERNS = [
    re.compile(r"(你是谁|你叫什么|介绍一下你自己|你是什么|自我介绍)"),
    re.compile(r"(你能做什么|有什么功能|怎么用|如何使用|帮助|帮我什么)"),
    re.compile(r"(我能查|我可以查|有哪些制度|能查哪些|权限范围|可见制度|有什么制度)"),
    re.compile(r"(api\s*key|apikey|大模型|什么模型|接入.*模型|离线|deepseek|ollama|当前.*模式|模型通道)"),
]

# 典型的多轮追问指代模式（省略了上一轮业务主语）
_FOLLOWUP_RE = re.compile(
    r"^(那|那么|如果|要是|还有|另外|继续|补充|部门经理|普通员工|高管|超时|超过|超标|怎么|如何|多少|多久|几天|几年|标准|比例|流程|惩罚|处罚|解除|退还|需要)"
)

_LEVEL_LABELS = {1: "公开 (PUBLIC)", 2: "内部 (INTERNAL)", 3: "机密 (CONFIDENTIAL)"}
_DEPT_LABELS = {
    "ALL": "全员通用",
    "RD": "研发部",
    "PROCUREMENT": "采购与招投标部",
    "FINANCE": "财务风控部",
    "INFOSEC": "信息安全部",
}


def classify_intent(question: str) -> str:
    """
    轻量前置意图路由：
    - greeting: 日常寒暄、致谢、确认
    - capability_help: 询问助手身份、使用方式或当前权限可查阅制度范围
    - policy_qa: 正式制度合规查询
    """
    cleaned = re.sub(r"[\s，。！？!?,.\-~～]+", "", question.strip().lower())
    if not cleaned:
        return "greeting"
    if cleaned in _GREETING_EXACT or (len(cleaned) <= 4 and any(g in cleaned for g in ("你好", "您好", "谢谢", "在吗"))):
        return "greeting"
    if len(cleaned) <= 26:
        for pat in _CAPABILITY_PATTERNS:
            if pat.search(cleaned):
                return "capability_help"
    return "policy_qa"


def build_conversational_reply(
    intent: str,
    auth: AuthContext,
    authorized_docs: List[Dict],
) -> str:
    """结合当前登录用户的实时 RBAC 授权范围，生成自然、专业、零越权泄露的引导回复。"""
    dept_name = _DEPT_LABELS.get(auth.department.upper(), auth.department)
    level_name = _LEVEL_LABELS.get(auth.clearance_level, str(auth.clearance_level))

    seen = {}
    for c in authorized_docs:
        if c["doc_code"] not in seen:
            seen[c["doc_code"]] = (c["doc_title"], c["security_level"])

    doc_lines = []
    for code, (title, lvl) in seen.items():
        tag = _LEVEL_LABELS.get(lvl, "")
        doc_lines.append(f"- **《{title}》**（`{code}` · {tag}）")

    docs_block = "\n".join(doc_lines) if doc_lines else "- 暂无生效中的授权制度文档"

    if intent == "greeting":
        header = (
            f"您好！我是 **GovPolicyRAG 政企制度合规智能助手**。\n\n"
            f"已自动识别您的安全权限画像：**{dept_name} · {level_name}**（仅检索您授权范围内的生效制度，并自动执行敏感信息脱敏与全链路审计）。"
        )
    else:
        header = (
            f"我是 **GovPolicyRAG 政企制度合规问答平台**，支持基于企业内网规章制度的**精准条款检索、原文高亮溯源、多轮追问与合规风控拦截**。\n\n"
            f"您当前身份为 **{dept_name} · {level_name}**，可查阅的有效制度范围如下："
        )

    examples = ["普通员工出差去深圳，住宿费每天上限多少？", "出差回来多久内必须提交报销？"]
    if auth.clearance_level >= 2:
        examples.append("发现重大数据泄露事件必须在多长时间内上报？")
    if auth.role.upper() == "ADMIN" or (auth.clearance_level >= 2 and auth.department.upper() == "PROCUREMENT"):
        examples.append("单项采购预算 50 万元以上需要采用什么采购方式？")
    if auth.clearance_level >= 3:
        examples.append("单笔 500 万元以上的大额资金支付需要哪些审批流程？")

    ex_block = "\n".join(f"- {q}" for q in examples)
    return (
        f"{header}\n\n"
        f"### 当前权限可查阅制度（共 {len(seen)} 份）\n{docs_block}\n\n"
        f"### 您可以这样直接向我提问\n{ex_block}"
    )


_STANDALONE_TASK_RE = re.compile(r"^(帮我|请帮我|请问|请|写一|生成|总结|翻译|解释|介绍)")


def rewrite_with_history(question: str, history: List[HistoryTurn]) -> Tuple[str, Optional[str]]:
    """
    多轮对话指代消解（Contextual Query Rewriting）：
    仅当当前问题呈现明显省略主语的追问特征时，才结合最近一条制度提问补全检索上下文，
    避免将全新的独立任务误拼到上一轮主题上。
    """
    q = question.strip()
    if not history or len(q) >= 24 or _STANDALONE_TASK_RE.match(q):
        return q, None

    last_user_q = None
    for turn in reversed(history):
        if turn.role == "user" and turn.content.strip():
            cand = turn.content.strip()
            if classify_intent(cand) == "policy_qa":
                last_user_q = cand
                break

    if not last_user_q:
        return q, None

    if _FOLLOWUP_RE.match(q) or len(q) <= 8:
        merged = f"{last_user_q}（追问：{q}）"
        return merged, merged
    return q, None
