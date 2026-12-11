package com.aidrclaw.quality.trigger;

import com.aidrclaw.core.entity.QualityState;
import com.aidrclaw.core.service.FlowSessionService;
import com.aidrclaw.quality.agent.QualityInspectionAgent;
import com.aidrclaw.quality.model.QualityReport;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * 质检触发器
 * 
 * 在录制完成后自动触发质检流程
 * 
 * @author aidrclaw
 * @since 1.0.0
 */
@Component
public class QualityInspectionTrigger {
    
    private static final Logger logger = LoggerFactory.getLogger(QualityInspectionTrigger.class);
    
    /**
     * 默认超时时间（3 分钟）
     */
    private static final int DEFAULT_TIMEOUT_SECONDS = 180;
    
    private final QualityInspectionAgent qualityInspectionAgent;
    private final FlowSessionService flowSessionService;
    private final ObjectMapper objectMapper;

    public QualityInspectionTrigger(QualityInspectionAgent qualityInspectionAgent,
                                    FlowSessionService flowSessionService,
                                    ObjectMapper objectMapper) {
        this.qualityInspectionAgent = qualityInspectionAgent;
        this.flowSessionService = flowSessionService;
        this.objectMapper = objectMapper;
    }
    
    /**
     * 触发质检（异步执行）
     * 
     * @param sessionId 会话 ID
     */
    @Async
    public void triggerInspection(String sessionId) {
        logger.info("Triggering quality inspection for session: {}", sessionId);
        
        try {
            QualityReport report = qualityInspectionAgent.inspectWithTimeout(
                    sessionId, DEFAULT_TIMEOUT_SECONDS);
            QualityState state = QualityState.fromReport(report);

            if (state == QualityState.SKIPPED) {
                logger.info("Quality inspection skipped for session {}: {}", sessionId, report.getReason());
            } else if (state == QualityState.PASSED) {
                logger.info("Quality inspection PASSED for session {}: score={}",
                        sessionId, report.getScore());
            } else {
                logger.warn("Quality inspection FAILED for session {}: score={}, reason={}",
                        sessionId, report.getScore(), report.getReason());
            }

            persist(sessionId, state, report);

        } catch (Exception e) {
            logger.error("Quality inspection trigger failed for session {}: {}", sessionId, e.getMessage());
        }
    }
    
    /**
     * 触发质检（同步执行）
     * 
     * @param sessionId 会话 ID
     * @return 质检报告
     */
    public QualityReport triggerInspectionSync(String sessionId) {
        logger.info("Triggering synchronous quality inspection for session: {}", sessionId);
        QualityReport report = qualityInspectionAgent.inspectWithTimeout(sessionId, DEFAULT_TIMEOUT_SECONDS);
        persist(sessionId, QualityState.fromReport(report), report);
        return report;
    }

    private void persist(String sessionId, QualityState state, QualityReport report) {
        boolean applicable = state == QualityState.PASSED || state == QualityState.FAILED;
        String json = null;
        try {
            json = objectMapper.writeValueAsString(report);
        } catch (Exception e) {
            logger.warn("质检报告序列化失败：{}", e.getMessage());
        }
        flowSessionService.saveQuality(sessionId, state,
                applicable ? report.getScore() : null,
                applicable ? report.getPassed() : null,
                json);
    }
}
