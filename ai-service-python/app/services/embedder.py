from __future__ import annotations

import hashlib
import re
from abc import ABC, abstractmethod
from typing import Dict, List

import numpy as np

from app.core.config import settings
from app.services.chunker import tokenize_text

# 政企制度语义同义词归一化表（增强零外网本地语义向量的泛化表达能力）
_SYNONYM_GROUPS: List[List[str]] = [
    ["住宿", "酒店", "宾馆", "房费", "住宿费"],
    ["打车", "网约车", "出租车", "车费", "返程交通"],
    ["高铁", "动车", "铁路", "火车"],
    ["飞机", "航班", "机票", "民航"],
    ["补助", "补贴", "津贴", "餐补"],
    ["发票", "票据", "凭证", "收据", "白条"],
    ["口令", "密码", "秘钥"],
    ["泄露", "泄密", "外泄", "防泄漏", "dlp"],
    ["公网", "外部", "第三方"],
    ["上报", "报告", "汇报", "通报"],
    ["采购", "买", "购买", "集采", "比选"],
    ["招标", "招投标", "投标", "评标", "中标"],
    ["围标", "串标", "关联关系", "黑名单"],
    ["保证金", "押金", "保函"],
    ["资金", "付款", "支付", "划款", "拨付", "转账"],
    ["备付金", "流动性", "刚性支出", "预警"],
    ["熔断", "冻结", "拦截", "回拨"],
    ["审批", "签批", "审议", "核准", "批准", "会签"],
    ["离职", "调动", "收回权限"],
    ["保存", "留存", "保留", "周期"],
    ["ukey", "u-key", "网银", "印鉴"],
]

_SYNONYM_MAP: Dict[str, str] = {}
for _idx, _grp in enumerate(_SYNONYM_GROUPS):
    _canon = f"syn_{_idx}"
    for _term in _grp:
        _SYNONYM_MAP[_term] = _canon


class BaseEmbedder(ABC):
    @abstractmethod
    def embed(self, text: str) -> List[float]:
        raise NotImplementedError


class LocalHashSemanticEmbedder(BaseEmbedder):
    """
    零外网、零 C 盘模型下载的确定性本地中文语义向量编码器：
    融合词级特征、政企同义词概念映射及中文字符 2-gram/3-gram 哈希投影，输出 L2 归一化稠密向量。
    """

    def __init__(self, dim: int = 256) -> None:
        self.dim = dim

    def _hash_feature(self, feat: str) -> tuple:
        digest = hashlib.blake2b(feat.encode("utf-8"), digest_size=8).digest()
        val = int.from_bytes(digest, "little")
        bucket = val % self.dim
        sign = 1.0 if ((val >> 32) & 1) == 0 else -1.0
        return bucket, sign

    def embed(self, text: str) -> List[float]:
        vec = np.zeros(self.dim, dtype=np.float32)
        if not text:
            return vec.tolist()

        lowered = text.lower()

        # 1. 词级与同义词概念特征（较高权重）
        tokens = tokenize_text(lowered)
        for tok in tokens:
            b, s = self._hash_feature(f"w:{tok}")
            vec[b] += s * 1.6
            if tok in _SYNONYM_MAP:
                cb, cs = self._hash_feature(_SYNONYM_MAP[tok])
                vec[cb] += cs * 2.4

        # 子串级同义词检测（避免分词边界漏检）
        for term, canon in _SYNONYM_MAP.items():
            if term in lowered:
                cb, cs = self._hash_feature(canon)
                vec[cb] += cs * 1.4

        # 2. 中文字符 2-gram 与 3-gram（捕捉细粒度语义）
        han_only = "".join(re.findall(r"[\u4e00-\u9fff0-9a-z]+", lowered))
        n = len(han_only)
        for i in range(max(0, n - 1)):
            bg = han_only[i : i + 2]
            b, s = self._hash_feature(f"c2:{bg}")
            vec[b] += s * 0.85
        for i in range(max(0, n - 2)):
            tg = han_only[i : i + 3]
            b, s = self._hash_feature(f"c3:{tg}")
            vec[b] += s * 0.55

        norm = float(np.linalg.norm(vec))
        if norm > 1e-8:
            vec /= norm
        return vec.tolist()


embedder = LocalHashSemanticEmbedder(dim=settings.EMBEDDING_DIM)
