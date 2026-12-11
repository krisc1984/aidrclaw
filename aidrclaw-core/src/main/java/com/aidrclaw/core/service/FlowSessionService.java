package com.aidrclaw.core.service;

import com.aidrclaw.core.entity.FlowSession;
import com.aidrclaw.core.mapper.FlowSessionMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 双录会话服务
 *
 * <p>对 flow_session 表做最小粒度的增查改，供 REST 层与流程插件共用。
 */
@Slf4j
@Service
public class FlowSessionService {

    private final FlowSessionMapper flowSessionMapper;

    public FlowSessionService(FlowSessionMapper flowSessionMapper) {
        this.flowSessionMapper = flowSessionMapper;
    }

    /**
     * 创建会话。sessionId 为空时自动生成，初始状态为 IDLE。
     */
    @Transactional
    public FlowSession create(FlowSession request) {
        FlowSession session = new FlowSession();
        session.setSessionId(request.getSessionId() != null && !request.getSessionId().isBlank()
                ? request.getSessionId()
                : UUID.randomUUID().toString());
        session.setState(request.getState() != null ? request.getState() : "IDLE");
        session.setCustomerName(request.getCustomerName());
        session.setProductCode(request.getProductCode());
        session.setStartTime(LocalDateTime.now());
        session.setCreatedAt(LocalDateTime.now());
        session.setUpdatedAt(LocalDateTime.now());

        flowSessionMapper.insert(session);
        log.info("创建双录会话：{}", session.getSessionId());
        return session;
    }

    public List<FlowSession> listAll() {
        return flowSessionMapper.selectAll();
    }

    public Optional<FlowSession> findBySessionId(String sessionId) {
        return Optional.ofNullable(flowSessionMapper.selectBySessionId(sessionId));
    }

    /**
     * 仅更新状态与结果，用于流程推进时的轻量写回。
     */
    @Transactional
    public boolean updateState(String sessionId, String state, String result) {
        FlowSession existing = flowSessionMapper.selectBySessionId(sessionId);
        if (existing == null) {
            return false;
        }
        existing.setState(state);
        existing.setResult(result);
        existing.setUpdatedAt(LocalDateTime.now());
        if ("COMPLETED".equalsIgnoreCase(state) || "ERROR".equalsIgnoreCase(state)) {
            existing.setEndTime(LocalDateTime.now());
        }
        flowSessionMapper.update(existing);
        return true;
    }

    /**
     * 记录录制文件信息（由上传接口调用）。
     */
    @Transactional
    public boolean attachRecording(String sessionId, Long fileId, String path, Long size, String mime) {
        FlowSession existing = flowSessionMapper.selectBySessionId(sessionId);
        if (existing == null) {
            return false;
        }
        existing.setRecordingFileId(fileId);
        existing.setRecordingPath(path);
        existing.setRecordingSize(size);
        existing.setRecordingMime(mime);
        existing.setUpdatedAt(LocalDateTime.now());
        flowSessionMapper.update(existing);
        return true;
    }

    /**
     * 写入质检结果（由质检接口调用）。
     */
    @Transactional
    public boolean saveQuality(String sessionId, Integer score, Boolean passed, String reportJson) {
        FlowSession existing = flowSessionMapper.selectBySessionId(sessionId);
        if (existing == null) {
            return false;
        }
        existing.setQualityScore(score);
        existing.setQualityPassed(passed);
        existing.setQualityReport(reportJson);
        existing.setUpdatedAt(LocalDateTime.now());
        flowSessionMapper.update(existing);
        return true;
    }
}