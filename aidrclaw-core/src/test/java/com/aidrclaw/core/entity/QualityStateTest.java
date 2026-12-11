package com.aidrclaw.core.entity;

import com.aidrclaw.quality.model.QualityReport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class QualityStateTest {

    @Test
    @DisplayName("报告为空时是 PENDING")
    void pendingWhenNoReport() {
        assertThat(QualityState.fromReport(null)).isEqualTo(QualityState.PENDING);
    }

    @Test
    @DisplayName("applicable=false 归为 SKIPPED，不当作不通过")
    void skippedWhenNotApplicable() {
        QualityReport report = QualityReport.builder()
                .applicable(false)
                .reason("未找到对话状态，无可质检内容")
                .build();
        assertThat(QualityState.fromReport(report)).isEqualTo(QualityState.SKIPPED);
    }

    @Test
    @DisplayName("passed=true 是 PASSED")
    void passed() {
        assertThat(QualityState.fromReport(QualityReport.builder().passed(true).build()))
                .isEqualTo(QualityState.PASSED);
    }

    @Test
    @DisplayName("passed=false 是 FAILED")
    void failed() {
        assertThat(QualityState.fromReport(QualityReport.builder().passed(false).build()))
                .isEqualTo(QualityState.FAILED);
    }

    @Test
    @DisplayName("setSkipped 会清空分数与通过标记")
    void setSkippedClearsScore() {
        QualityReport report = QualityReport.builder().score(80).passed(true).build();
        report.setSkipped("没有录制文件");
        assertThat(report.getApplicable()).isFalse();
        assertThat(report.getScore()).isNull();
        assertThat(report.getPassed()).isNull();
        assertThat(report.getReason()).isEqualTo("没有录制文件");
    }
}
