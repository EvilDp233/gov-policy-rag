package com.govrag.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.govrag.client.AiServiceClient;
import com.govrag.common.BizException;
import com.govrag.common.ErrorCode;
import com.govrag.entity.EvalRun;
import com.govrag.mapper.EvalRunMapper;
import com.govrag.security.UserPrincipal;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class EvalService {

    private final AiServiceClient aiServiceClient;
    private final EvalRunMapper evalRunMapper;
    private final ObjectMapper objectMapper;

    public EvalService(AiServiceClient aiServiceClient, EvalRunMapper evalRunMapper, ObjectMapper objectMapper) {
        this.aiServiceClient = aiServiceClient;
        this.evalRunMapper = evalRunMapper;
        this.objectMapper = objectMapper;
    }

    public Map<String, Object> triggerEvaluation(UserPrincipal user, String runName, int topK) {
        JsonNode result = aiServiceClient.runEvaluation(topK);
        String name = (runName != null && !runName.isBlank())
                ? runName.trim()
                : "多策略对比评测 " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));

        EvalRun entity = new EvalRun();
        entity.setRunName(name);
        entity.setTriggeredBy(user.getUserId());
        entity.setDatasetSize(result.path("dataset_size").asInt(0));
        entity.setLlmProvider(result.path("llm_provider").asText("local_extractive"));
        entity.setSummaryJson(result.path("strategies").toString());
        entity.setDetailJson(result.path("details").toString());
        entity.setCreatedAt(LocalDateTime.now());
        evalRunMapper.insert(entity);

        return toDetailMap(entity);
    }

    public List<Map<String, Object>> listRuns() {
        List<EvalRun> runs = evalRunMapper.selectList(
                new LambdaQueryWrapper<EvalRun>().orderByDesc(EvalRun::getCreatedAt, EvalRun::getId)
        );
        return runs.stream().map(this::toSummaryMap).toList();
    }

    public Map<String, Object> getRunDetail(Long id) {
        EvalRun run = evalRunMapper.selectById(id);
        if (run == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "评测记录不存在: " + id);
        }
        return toDetailMap(run);
    }

    private Map<String, Object> toSummaryMap(EvalRun r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.getId());
        m.put("runName", r.getRunName());
        m.put("datasetSize", r.getDatasetSize());
        m.put("llmProvider", r.getLlmProvider());
        m.put("strategies", parseJsonSafe(r.getSummaryJson()));
        m.put("createdAt", r.getCreatedAt());
        return m;
    }

    private Map<String, Object> toDetailMap(EvalRun r) {
        Map<String, Object> m = toSummaryMap(r);
        m.put("details", parseJsonSafe(r.getDetailJson()));
        return m;
    }

    private Object parseJsonSafe(String json) {
        try {
            return objectMapper.readValue(json, Object.class);
        } catch (Exception ex) {
            return Map.of();
        }
    }
}
