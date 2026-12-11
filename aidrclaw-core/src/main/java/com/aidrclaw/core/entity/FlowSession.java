package com.aidrclaw.core.entity;

import java.time.LocalDateTime;

public class FlowSession {
    private Long id;
    private String sessionId;
    private String state;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private String result;
    private String customerName;
    private String productCode;
    private Integer qualityScore;
    private Boolean qualityPassed;
    /** 质检状态，见 {@link QualityState}；数据库存枚举名 */
    private QualityState qualityState = QualityState.PENDING;
    private Long recordingFileId;
    private String recordingPath;
    private Long recordingSize;
    private String recordingMime;
    private String qualityReport;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public FlowSession() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public String getState() {
        return state;
    }

    public void setState(String state) {
        this.state = state;
    }

    public LocalDateTime getStartTime() {
        return startTime;
    }

    public void setStartTime(LocalDateTime startTime) {
        this.startTime = startTime;
    }

    public LocalDateTime getEndTime() {
        return endTime;
    }

    public void setEndTime(LocalDateTime endTime) {
        this.endTime = endTime;
    }

    public String getResult() {
        return result;
    }

    public void setResult(String result) {
        this.result = result;
    }

    public String getCustomerName() {
        return customerName;
    }

    public void setCustomerName(String customerName) {
        this.customerName = customerName;
    }

    public String getProductCode() {
        return productCode;
    }

    public void setProductCode(String productCode) {
        this.productCode = productCode;
    }

    public Integer getQualityScore() {
        return qualityScore;
    }

    public void setQualityScore(Integer qualityScore) {
        this.qualityScore = qualityScore;
    }

    public Boolean getQualityPassed() {
        return qualityPassed;
    }

    public void setQualityPassed(Boolean qualityPassed) {
        this.qualityPassed = qualityPassed;
    }

    public QualityState getQualityState() {
        return qualityState;
    }

    public void setQualityState(QualityState qualityState) {
        this.qualityState = qualityState;
    }

    public Long getRecordingFileId() {
        return recordingFileId;
    }

    public void setRecordingFileId(Long recordingFileId) {
        this.recordingFileId = recordingFileId;
    }

    public String getRecordingPath() {
        return recordingPath;
    }

    public void setRecordingPath(String recordingPath) {
        this.recordingPath = recordingPath;
    }

    public Long getRecordingSize() {
        return recordingSize;
    }

    public void setRecordingSize(Long recordingSize) {
        this.recordingSize = recordingSize;
    }

    public String getRecordingMime() {
        return recordingMime;
    }

    public void setRecordingMime(String recordingMime) {
        this.recordingMime = recordingMime;
    }

    public String getQualityReport() {
        return qualityReport;
    }

    public void setQualityReport(String qualityReport) {
        this.qualityReport = qualityReport;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
