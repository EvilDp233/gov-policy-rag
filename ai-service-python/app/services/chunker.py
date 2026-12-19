from __future__ import annotations

import os
import re
from pathlib import Path
from typing import Dict, List, Tuple

import jieba

# 将 jieba 临时词典缓存定向到项目运行目录/E 盘缓存，避免落盘到 C 盘 Temp
_JIEBA_TMP = Path(os.getenv("TEMP", str(Path(__file__).resolve().parents[3] / "data" / "runtime" / "tmp")))
_JIEBA_TMP.mkdir(parents=True, exist_ok=True)
jieba.dt.tmp_dir = str(_JIEBA_TMP)

# 注入政企高频专有词，提升 BM25 精准分词质量
_DOMAIN_WORDS = [
    "差旅费", "住宿费", "伙食补助", "市内交通", "二等座", "一等座", "商务座",
    "数电发票", "纳税人识别号", "一线城市", "新一线", "网约车", "加班交通费",
    "业务招待", "事前审批", "分管领导", "信息安全部", "双因素认证", "公网大模型",
    "敏感信息", "审计日志", "应急响应中心", "数据防泄漏", "最小权限原则",
    "竞争性谈判", "竞争性磋商", "公开招标", "公开比选", "围标串标", "一票否决",
    "评标委员会", "外部专家", "履约保证金", "黑名单", "联合会签", "化整为零",
    "核心备付金", "刚性支出", "流动性预警", "风控熔断", "电话回拨", "非白名单",
    "三重一大", "党委会", "董事会", "总经理办公会", "财务总监", "一案双查",
    "U-Key", "SOC", "DLP", "MFA", "PII", "TraceId", "RBAC",
]
for _w in _DOMAIN_WORDS:
    jieba.add_word(_w)

_CHAPTER_RE = re.compile(r"^\s*#{0,6}\s*(第[一二三四五六七八九十百千0-9]+章[^\n]*)$")
_ARTICLE_RE = re.compile(r"^\s*(?:\*\*)?(第[一二三四五六七八九十百千0-9]+条)(?:\*\*)?[\s　:：]*(.*)$")
_TOKEN_SPECIAL_RE = re.compile(r"第[一二三四五六七八九十百千0-9]+条|[A-Za-z0-9]+(?:[-_.][A-Za-z0-9]+)*%?(?:万元|元|天|日|年|倍|小时|分钟|公里|个工作日|个自然日|人|位|次)?")

_STOPWORDS = {
    "的", "了", "在", "是", "我", "有", "和", "就", "不", "人", "都", "一", "一个",
    "上", "也", "很", "到", "说", "要", "去", "你", "会", "着", "没有", "看", "好",
    "自己", "这", "那", "吗", "呢", "啊", "吧", "请问", "可以", "什么", "怎么",
    "多少", "哪些", "如何", "是否", "或者", "以及", "关于", "对于", "按照", "进行",
    "应当", "必须", "规定", "办法", "细则", "公司", "员工", "需要", "一般",
}


def tokenize_text(text: str) -> List[str]:
    """中文精细分词 + 保留条款号/数值单位/专有缩写 token。"""
    if not text:
        return []
    tokens: List[str] = []
    # 1. 提取完整数字带单位、英文缩写、条款号
    for m in _TOKEN_SPECIAL_RE.findall(text):
        tok = m.strip().lower()
        if len(tok) >= 2:
            tokens.append(tok)

    # 2. jieba 搜索引擎模式分词（增强长词与子词双覆盖）
    for w in jieba.cut_for_search(text):
        w = w.strip().lower()
        if not w or w in _STOPWORDS:
            continue
        if re.fullmatch(r"[\W_]+", w):
            continue
        if len(w) == 1 and not ("\u4e00" <= w <= "\u9fff" and w in ("钱", "税", "假")):
            continue
        tokens.append(w)
    return tokens


def _split_long_article(content: str, max_len: int = 650, overlap: int = 60) -> List[str]:
    if len(content) <= max_len:
        return [content]
    sentences = re.split(r"(?<=[。；！？\n])", content)
    chunks: List[str] = []
    buf = ""
    for sent in sentences:
        if not sent:
            continue
        if len(buf) + len(sent) <= max_len:
            buf += sent
        else:
            if buf.strip():
                chunks.append(buf.strip())
            tail = buf[-overlap:] if overlap > 0 and len(buf) > overlap else ""
            buf = (tail + sent).strip()
    if buf.strip():
        chunks.append(buf.strip())
    return chunks or [content]


def split_policy_into_chunks(
    doc_id: int,
    doc_code: str,
    doc_title: str,
    department: str,
    security_level: int,
    status: str,
    text: str,
) -> List[Dict]:
    """
    政企公文条款级结构化切分器：
    优先按“第X章 / 第X条”完整切分并保留层级元数据；若非条款结构则回退段落滑窗切分。
    """
    lines = [line.rstrip() for line in text.replace("\r\n", "\n").split("\n")]
    current_chapter = "正文"
    articles: List[Tuple[str, str, str]] = []  # (chapter, article_no, body)
    cur_article_no = ""
    cur_lines: List[str] = []

    def _flush() -> None:
        nonlocal cur_article_no, cur_lines
        if cur_article_no and cur_lines:
            body = "\n".join(cur_lines).strip()
            if body:
                articles.append((current_chapter, cur_article_no, body))
        cur_article_no = ""
        cur_lines = []

    for raw in lines:
        line = raw.strip()
        if not line:
            continue
        m_chap = _CHAPTER_RE.match(line)
        if m_chap:
            _flush()
            current_chapter = m_chap.group(1).strip()
            continue

        m_art = _ARTICLE_RE.match(line)
        if m_art:
            _flush()
            cur_article_no = m_art.group(1).strip()
            rest = m_art.group(2).strip()
            cur_lines = [f"{cur_article_no} {rest}".strip()]
            continue

        if cur_article_no:
            cur_lines.append(line)

    _flush()

    raw_chunks: List[Tuple[str, str, str]] = []
    if articles:
        for chap, art_no, body in articles:
            for piece in _split_long_article(body):
                raw_chunks.append((chap, art_no, piece))
    else:
        # 兜底：按非空段落聚合切分
        paras = [p.strip() for p in re.split(r"\n{2,}", text.strip()) if p.strip()]
        buf = ""
        idx = 1
        for p in paras:
            if len(buf) + len(p) + 1 <= 450:
                buf = f"{buf}\n{p}".strip() if buf else p
            else:
                if buf:
                    raw_chunks.append(("正文", f"段落{idx}", buf))
                    idx += 1
                buf = p
        if buf:
            raw_chunks.append(("正文", f"段落{idx}", buf))

    results: List[Dict] = []
    for i, (chap, art_no, content) in enumerate(raw_chunks, start=1):
        # 将制度名与章节拼入检索词袋，提升标题语义与精准条款匹配能力
        searchable_text = f"{doc_title} {chap} {art_no} {content}"
        results.append(
            {
                "chunk_id": f"doc{doc_id}_c{i:02d}",
                "doc_id": doc_id,
                "doc_code": doc_code,
                "doc_title": doc_title,
                "department": department.upper(),
                "security_level": int(security_level),
                "status": status.upper(),
                "chapter": chap,
                "article_no": art_no,
                "chunk_index": i,
                "content": content,
                "tokens": tokenize_text(searchable_text),
            }
        )
    return results
