from __future__ import annotations

import json
import re
import time
from typing import Dict, List, Optional, Tuple

from app.schemas.models import AuthContext, CitationItem
from app.services.llm_provider import call_raw_llm_chat
from app.services.retriever import HybridRetriever
from app.storage.chunk_store import SqliteChunkStore, chunk_store as default_store


_AMOUNT_WAN_RE = re.compile(r"(?:总金额|合同价款|合同总额|采购预算|付款金额|金额|价款)[^\d]{0,12}(\d+(?:\.\d+)?)\s*万(?:元)?")
_AMOUNT_YUAN_RE = re.compile(r"(?:总金额|合同价款|合同总额|采购预算|金额|价款)[^\d]{0,12}(\d{1,3}(?:,\d{3})+|\d{5,9})(?:\.\d+)?\s*元")
_BOND_PCT_RE = re.compile(r"履约保证金[^%\n。；]{0,28}?(\d+(?:\.\d+)?)\s*%")


def _extract_max_amount_wan(text: str) -> Optional[float]:
    amounts: List[float] = []
    for m in _AMOUNT_WAN_RE.findall(text):
        try:
            amounts.append(float(m))
        except ValueError:
            pass
    for m in _AMOUNT_YUAN_RE.findall(text):
        try:
            amounts.append(float(m.replace(",", "")) / 10000.0)
        except ValueError:
            pass
    return max(amounts) if amounts else None


def _run_deterministic_rules(
    title: str,
    doc_type: str,
    text: str,
    auth: AuthContext,
) -> Tuple[List[Dict], Optional[float]]:
    """
    引擎 A（确定性硬规则引擎）：
    纯代码校验刚性合规红线，零幻觉、100% 可复现；并按当前用户密级裁剪引用制度标签。
    """
    findings: List[Dict] = []
    max_wan = _extract_max_amount_wan(text)

    # RULE-01: 50万元以上公开招标红线
    if max_wan is not None and max_wan >= 50.0:
        has_public_bid = any(k in text for k in ("公开招标", "公共资源交易平台"))
        mentions_bypass = any(k in text for k in ("直采", "直接采购", "询价采购", "单一来源", "免招标", "不招标"))
        if mentions_bypass or not has_public_bid:
            findings.append(
                {
                    "rule_id": "RULE-01",
                    "source": "RULE_ENGINE",
                    "severity": "HIGH",
                    "category": "采购方式越权红线",
                    "title": f"合同金额达 {max_wan:.1f} 万元，涉嫌规避公开招标程序",
                    "evidence": "合同金额达到或超过 50 万元公开招标门槛，但正文未明确公开招标流程或拟采用直采/询价方式。",
                    "policy_ref": "《采购与招投标合规审查实施细则》第二条" if auth.clearance_level >= 2 else "企业招投标分级金额合规基线（50万元公开招标门槛）",
                    "suggestion": "单项预算达到 50 万元（含）以上原则上必须执行公开招标；若属法定单一来源情形，须另附专项论证与审批文件。",
                }
            )

    # RULE-02: 履约保证金超过 10% 红线
    bond_pcts = [float(x) for x in _BOND_PCT_RE.findall(text)]
    if bond_pcts and max(bond_pcts) > 10.0:
        pct = max(bond_pcts)
        findings.append(
            {
                "rule_id": "RULE-02",
                "source": "RULE_ENGINE",
                "severity": "HIGH",
                "category": "履约保证金超限",
                "title": f"履约保证金比例设置为 {pct:.1f}%，超过 10% 法定与内控上限",
                "evidence": f"正文约定履约保证金比例为 {pct:.1f}%。",
                "policy_ref": "《采购与招投标合规审查实施细则》第九条" if auth.clearance_level >= 2 else "采购合同履约保证金 10% 上限红线",
                "suggestion": "请将履约保证金比例下调至中标合同总金额的 10% 以内，并优先采用银行保函或对公转账收取。",
            }
        )

    # RULE-03: 个人账户 / 现金 / 白条收付款红线
    bad_pay_hits = [k for k in ("个人账户", "个人银行卡", "私人账户", "现金缴纳", "现金支付", "手写收据", "白条入账") if k in text]
    if bad_pay_hits:
        findings.append(
            {
                "rule_id": "RULE-03",
                "source": "RULE_ENGINE",
                "severity": "HIGH",
                "category": "资金收付账户违规",
                "title": f"存在严禁的资金收付或票据方式（命中：{', '.join(bad_pay_hits)}）",
                "evidence": f"合同文本包含违规关键词：{', '.join(bad_pay_hits)}。",
                "policy_ref": "《采购与招投标合规审查实施细则》第九条 / 《员工差旅费与日常报销管理办法》第九条",
                "suggestion": "必须改为对公银行账户转账或银行保函，并明确要求提供合法有效的增值税数电发票。",
            }
        )

    # RULE-04: 化整为零拆分合同红线
    split_hits = [k for k in ("拆分合同", "化整为零", "分拆签署", "拆单", "分批签约以规避") if k in text]
    if split_hits:
        findings.append(
            {
                "rule_id": "RULE-04",
                "source": "RULE_ENGINE",
                "severity": "HIGH",
                "category": "拆单规避监管红线",
                "title": f"检测到化整为零拆分合同意图（命中：{', '.join(split_hits)}）",
                "evidence": f"正文中出现疑似拆单规避审批表述：{', '.join(split_hits)}。",
                "policy_ref": "《采购与招投标合规审查实施细则》第三条 / 《员工差旅费与日常报销管理办法》第三条",
                "suggestion": "同一预算项下采购须合并立项与招标，严禁拆分规避公开招标或高层审批。",
            }
        )

    # RULE-05: 30万元以上合同三方联合会签检查
    if max_wan is not None and max_wan >= 30.0:
        has_legal_fin = ("法务" in text and "财务" in text) or ("联合会签" in text)
        if not has_legal_fin:
            findings.append(
                {
                    "rule_id": "RULE-05",
                    "source": "RULE_ENGINE",
                    "severity": "MEDIUM",
                    "category": "合同会签程序缺失",
                    "title": f"金额达 {max_wan:.1f} 万元（≥30万），未明确采购/法务/财务三方联合会签条款",
                    "evidence": "单笔合同达到 30 万元联合会签门槛，正文中未体现法务合规与财务审查前置要求。",
                    "policy_ref": "《采购与招投标合规审查实施细则》第八条" if auth.clearance_level >= 2 else "大额合同法务与财务会签要求",
                    "suggestion": "签署盖章前必须补齐采购部、法务合规部与财务部三方联合会签审批单。",
                }
            )

    # RULE-06: 大额资金“三重一大”审批提醒（按密级脱敏展示条款名）
    if max_wan is not None and max_wan >= 500.0:
        has_board = ("党委会" in text and "董事会" in text) or ("三重一大" in text)
        if not has_board:
            findings.append(
                {
                    "rule_id": "RULE-06",
                    "source": "RULE_ENGINE",
                    "severity": "HIGH",
                    "category": "大额资金审批权限预警",
                    "title": f"合同金额达 {max_wan:.1f} 万元（≥500万），触及重大资金决策审批红线",
                    "evidence": "合同总价超过 500 万元，正文中未附重大事项集体决策审批前置说明。",
                    "policy_ref": "《核心资金审批与内控风控管理细则》第二条（机密）" if auth.clearance_level >= 3 else "公司大额资金分级审批内控要求（请提交财务风控部复核）",
                    "suggestion": "须按公司“三重一大”决策程序提交党委会前置研究并报董事会批准后方可执行拨付。" if auth.clearance_level >= 3 else "涉及超大额资金支出，请在签约前提交财务风控部按内部最高分级权限履行审批。",
                }
            )

    # RULE-07: 生成式 AI 与数据防泄漏（DLP）红线
    dlp_hits = [k for k in ("公网大模型", "外部免费AI", "上传至第三方平台", "不做脱敏", "明文传输", "个人U盘") if k in text]
    if dlp_hits:
        findings.append(
            {
                "rule_id": "RULE-07",
                "source": "RULE_ENGINE",
                "severity": "HIGH",
                "category": "数据防泄漏（DLP）红线",
                "title": f"存在数据外泄或违规使用外部 AI 风险（命中：{', '.join(dlp_hits)}）",
                "evidence": f"合同或方案文本包含高危安全表述：{', '.join(dlp_hits)}。",
                "policy_ref": "《信息系统安全与数据防泄漏管理规定》第五条、第六条、第七条" if auth.clearance_level >= 2 else "企业数据安全与防泄漏合规红线",
                "suggestion": "必须删去将内部数据/源码传输至未经审批公网工具的条款，补充 PII 脱敏、私有化隔离与保密违约责任条款。",
            }
        )

    # RULE-08: 必备合同要素完整性核查
    missing_clauses = []
    if not any(k in text for k in ("验收", "交付标准")):
        missing_clauses.append("验收与交付标准")
    if not any(k in text for k in ("违约", "赔偿")):
        missing_clauses.append("违约责任条款")
    if not any(k in text for k in ("保密", "数据安全", "商业秘密")):
        missing_clauses.append("保密与数据安全条款")
    if missing_clauses:
        findings.append(
            {
                "rule_id": "RULE-08",
                "source": "RULE_ENGINE",
                "severity": "LOW",
                "category": "合同必备条款缺失",
                "title": f"缺少基础必备条款：{'、'.join(missing_clauses)}",
                "evidence": "全文未检索到上述关键合同保障要件。",
                "policy_ref": "企业标准合同范本与内控合规审查清单",
                "suggestion": f"建议在正式签约前补充完善：{'、'.join(missing_clauses)}，降低履约争议风险。",
            }
        )

    return findings, max_wan


def _parse_llm_findings_json(raw_text: str) -> List[Dict]:
    """容错解析大模型返回的 JSON 风险数组（兼容 ```json ... ``` 代码块包装）。"""
    if not raw_text:
        return []
    cleaned = raw_text.strip()
    m = re.search(r"```(?:json)?\s*(\[[\s\S]*?\])\s*```", cleaned)
    if m:
        cleaned = m.group(1)
    else:
        start = cleaned.find("[")
        end = cleaned.rfind("]")
        if start != -1 and end != -1 and end > start:
            cleaned = cleaned[start : end + 1]
    try:
        arr = json.loads(cleaned)
        if not isinstance(arr, list):
            return []
        normalized: List[Dict] = []
        for idx, item in enumerate(arr[:6], start=1):
            if not isinstance(item, dict):
                continue
            sev = str(item.get("severity", "MEDIUM")).upper()
            if sev not in ("HIGH", "MEDIUM", "LOW"):
                sev = "MEDIUM"
            title = str(item.get("title") or "").strip()
            if not title:
                continue
            normalized.append(
                {
                    "rule_id": f"AI-{idx:02d}",
                    "source": "AI_SEMANTIC",
                    "severity": sev,
                    "category": str(item.get("category") or "语义条款风险").strip(),
                    "title": title,
                    "evidence": str(item.get("evidence") or "").strip(),
                    "policy_ref": str(item.get("policy_ref") or "语义合规与法务风控审查").strip(),
                    "suggestion": str(item.get("suggestion") or "").strip(),
                }
            )
        return normalized
    except Exception:
        return []


class ComplianceReviewer:
    """
    合同与采购文件双引擎智能合规审查器：
    1) 确定性硬规则引擎扫描刚性合规红线；
    2) 在用户 RBAC 授权范围内检索关联企业制度原文；
    3) 调用统一 LLM 适配器做软性语义风险审查（霸王条款/付款倒挂/权责不对等/免责陷阱），合并打分。
    """

    def __init__(self, store: SqliteChunkStore = default_store) -> None:
        self.retriever = HybridRetriever(store=store)

    def review(
        self,
        title: str,
        doc_type: str,
        content_text: str,
        auth: AuthContext,
        thinking_level: str = "medium",
        force_extractive: bool = False,
    ) -> Dict:
        t0 = time.perf_counter()

        # 1. 硬规则扫描
        rule_findings, detected_wan = _run_deterministic_rules(title, doc_type, content_text, auth)

        # 2. 基于 RBAC 前置隔离检索相关制度依据
        probe_query = f"{title} {doc_type} {content_text[:400]}"
        citations, _, _ = self.retriever.retrieve(probe_query, auth, strategy="hybrid_rerank", top_k=5)
        matched_citations = [c for c in citations if c.score >= 0.25][:4]

        # 3. 语义软性风险审查（DeepSeek / Ollama）
        ai_findings: List[Dict] = []
        provider_used = "rule_engine_only"
        usage_dict = None

        if not force_extractive:
            policy_ctx = "\n".join(
                f"- 《{c.doc_title}》{c.article_no}：{c.snippet[:160]}"
                for c in matched_citations
            ) or "（当前权限范围仅适用通用法务与合同风控基线）"
            existing_titles = "；".join(f["title"] for f in rule_findings) or "无"

            sys_prompt = (
                "你是央国企法务合规与招投标风控专家。请对用户提交的合同/采购文件草案执行深度语义风险审查，"
                "重点识别确定性规则之外的软性风险：如霸王条款、预付款比例过高/付款与验收倒挂、逾期自动视为验收合格、"
                "乙方单方免责或责任上限过低、知识产权归属不利、违约金不对等、账期与质保漏洞等。\n"
                "严格要求：仅输出合法 JSON 数组（不要输出任何额外解释文字），最多 4 条最关键的额外语义风险，每项格式：\n"
                '[{"severity":"HIGH|MEDIUM|LOW","category":"类别","title":"风险标题","evidence":"原文依据摘录","policy_ref":"对应制度或法务原则","suggestion":"具体修改条款建议"}]'
            )
            user_prompt = (
                f"【待审文件名称】{title}（类型：{doc_type}）\n"
                f"【已命中的硬规则风险（请勿重复，专注补充其他语义风险）】{existing_titles}\n"
                f"【当前用户授权参考制度】\n{policy_ctx}\n\n"
                f"【待审文件正文】\n{content_text[:3500]}"
            )
            llm_res = call_raw_llm_chat(sys_prompt, user_prompt, history=None, thinking_level=thinking_level)
            if llm_res.answer:
                ai_findings = _parse_llm_findings_json(llm_res.answer)
                provider_used = llm_res.provider_used
                if llm_res.usage:
                    usage_dict = llm_res.usage.model_dump()

        all_findings = rule_findings + ai_findings
        high_cnt = sum(1 for f in all_findings if f["severity"] == "HIGH")
        med_cnt = sum(1 for f in all_findings if f["severity"] == "MEDIUM")
        low_cnt = sum(1 for f in all_findings if f["severity"] == "LOW")

        # 综合合规评分 (0-100)
        score = max(0, 100 - high_cnt * 22 - med_cnt * 10 - low_cnt * 4)
        overall_level = "HIGH" if high_cnt > 0 else ("MEDIUM" if med_cnt > 0 else "LOW")
        summary = (
            f"本次采用「确定性硬规则引擎 + 授权制度比对 + AI 语义风控」完成审查，共检出 {len(all_findings)} 项风险"
            f"（高风险 {high_cnt} 项、中风险 {med_cnt} 项、低风险 {low_cnt} 项），综合合规得分 {score} 分。"
        )
        if high_cnt > 0:
            summary += "存在刚性合规红线问题，建议驳回修改并补齐前置审批后再行签约。"
        elif med_cnt > 0:
            summary += "存在若干程序或条款瑕疵，建议结合修改建议完善后提交复核。"
        else:
            summary += "未发现重大合规红线，符合基础签约风控要求。"

        return {
            "title": title,
            "doc_type": doc_type,
            "detected_amount_wan": detected_wan,
            "compliance_score": score,
            "overall_risk_level": overall_level,
            "high_risk_count": high_cnt,
            "medium_risk_count": med_cnt,
            "low_risk_count": low_cnt,
            "summary": summary,
            "findings": all_findings,
            "matched_citations": [c.model_dump() for c in matched_citations],
            "llm_provider": provider_used,
            "usage": usage_dict,
            "latency_ms": int((time.perf_counter() - t0) * 1000),
        }


compliance_reviewer = ComplianceReviewer()
