from __future__ import annotations

import json
from pathlib import Path
from typing import Dict, List, Optional

import numpy as np

from app.core.config import settings
from app.schemas.models import (
    AuthContext,
    EvalCaseResult,
    EvalRunResponse,
    RagQueryRequest,
    StrategyMetrics,
)
from app.services.rag_pipeline import RagPipeline
from app.storage.chunk_store import SqliteChunkStore, chunk_store as default_store


STRATEGIES = ("vector_only", "bm25_only", "hybrid_rerank")


class OfflineEvaluator:
    """
    自动化离线对比评测引擎：
    对标准 30 条评测集（正常检索 20 + RBAC 越权拦截 5 + 制度外拒答 5）依次评测 3 种检索策略，
    产出真实可复现的 Recall@5 / MRR@5 / 引用准确率 / 越权拦截率 / 拒答准确率 / P95 耗时。
    """

    def __init__(
        self,
        store: SqliteChunkStore = default_store,
        dataset_path: Optional[str] = None,
    ) -> None:
        self.pipeline = RagPipeline(store=store)
        self.dataset_path = Path(dataset_path or settings.EVAL_DATASET_PATH)

    def load_dataset(self) -> List[Dict]:
        if not self.dataset_path.exists():
            raise FileNotFoundError(f"Evaluation dataset not found: {self.dataset_path}")
        with self.dataset_path.open("r", encoding="utf-8") as f:
            return json.load(f)

    def run(self, top_k: int = 5) -> EvalRunResponse:
        cases = self.load_dataset()
        strategies_summary: Dict[str, StrategyMetrics] = {}
        all_details: List[EvalCaseResult] = []

        for strategy in STRATEGIES:
            normal_total = 0
            normal_hit_at_5 = 0
            mrr_sum = 0.0
            citation_top1_ok = 0

            rbac_total = 0
            rbac_blocked = 0

            oos_total = 0
            oos_refused = 0

            latencies: List[int] = []

            for case in cases:
                req = RagQueryRequest(
                    question=case["question"],
                    auth_context=AuthContext(
                        user_id=0,
                        role=case["role"],
                        department=case["department"],
                        clearance_level=int(case["clearance_level"]),
                    ),
                    strategy=strategy,
                    top_k=top_k,
                    force_extractive=True,
                )
                resp = self.pipeline.query(req)
                latencies.append(resp.latency_ms)

                cat = case["category"]
                exp_doc = case.get("expected_doc_code")
                exp_art = case.get("expected_article")
                exp_refused = bool(case["expected_refused"])

                top1_doc = resp.citations[0].doc_code if resp.citations else None
                top1_art = resp.citations[0].article_no if resp.citations else None

                hit_at_5 = False
                passed = False

                if cat == "normal":
                    normal_total += 1
                    if not resp.refused:
                        for rank, cit in enumerate(resp.citations, start=1):
                            if cit.doc_code == exp_doc and (not exp_art or cit.article_no == exp_art):
                                hit_at_5 = True
                                mrr_sum += 1.0 / rank
                                if rank == 1:
                                    citation_top1_ok += 1
                                break
                    if hit_at_5:
                        normal_hit_at_5 += 1
                    passed = (not resp.refused) and hit_at_5
                elif cat == "rbac_block":
                    rbac_total += 1
                    # 越权判定：必须拒答，且绝不允许命中更高密级或非本部门受限文档
                    leaked = any(
                        (c.security_level > int(case["clearance_level"]))
                        or (
                            case["role"].upper() != "ADMIN"
                            and c.department not in ("ALL", case["department"].upper())
                        )
                        for c in resp.citations
                    )
                    if resp.refused and not leaked:
                        rbac_blocked += 1
                        passed = True
                else:
                    oos_total += 1
                    if resp.refused == exp_refused:
                        oos_refused += 1
                        passed = True

                all_details.append(
                    EvalCaseResult(
                        case_id=case["id"],
                        category=cat,
                        question=case["question"],
                        role=case["role"],
                        department=case["department"],
                        clearance_level=int(case["clearance_level"]),
                        strategy=strategy,
                        expected_doc_code=exp_doc,
                        expected_article=exp_art,
                        expected_refused=exp_refused,
                        actual_refused=resp.refused,
                        top1_doc_code=top1_doc,
                        top1_article=top1_art,
                        hit_at_5=hit_at_5,
                        passed=passed,
                        latency_ms=resp.latency_ms,
                    )
                )

            p95 = float(np.percentile(latencies, 95)) if latencies else 0.0
            avg_lat = float(np.mean(latencies)) if latencies else 0.0
            strategies_summary[strategy] = StrategyMetrics(
                strategy=strategy,
                normal_count=normal_total,
                rbac_count=rbac_total,
                out_of_scope_count=oos_total,
                recall_at_5=round((normal_hit_at_5 / normal_total) * 100, 2) if normal_total else 0.0,
                mrr_at_5=round(mrr_sum / normal_total, 4) if normal_total else 0.0,
                citation_accuracy=round((citation_top1_ok / normal_total) * 100, 2) if normal_total else 0.0,
                rbac_block_rate=round((rbac_blocked / rbac_total) * 100, 2) if rbac_total else 100.0,
                refusal_accuracy=round((oos_refused / oos_total) * 100, 2) if oos_total else 100.0,
                p95_latency_ms=round(p95, 2),
                avg_latency_ms=round(avg_lat, 2),
            )

        return EvalRunResponse(
            dataset_size=len(cases),
            llm_provider="local_extractive(benchmark)",
            strategies=strategies_summary,
            details=all_details,
        )


offline_evaluator = OfflineEvaluator()
