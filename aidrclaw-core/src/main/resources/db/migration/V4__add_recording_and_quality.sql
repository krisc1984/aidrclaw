-- V4: 双录文件与质检报告落库
-- 录制文件通过 storage 插件保存后，把引用写回会话；质检结果写入评分字段

ALTER TABLE flow_session ADD COLUMN recording_file_id BIGINT;
ALTER TABLE flow_session ADD COLUMN recording_path VARCHAR(512);
ALTER TABLE flow_session ADD COLUMN recording_size BIGINT;
ALTER TABLE flow_session ADD COLUMN recording_mime VARCHAR(128);
ALTER TABLE flow_session ADD COLUMN quality_report TEXT;

COMMENT ON COLUMN flow_session.recording_file_id IS 'storage_file 表主键';
COMMENT ON COLUMN flow_session.recording_path IS '录制文件落盘路径';
COMMENT ON COLUMN flow_session.recording_size IS '录制文件大小（字节）';
COMMENT ON COLUMN flow_session.recording_mime IS '录制文件 MIME 类型';
COMMENT ON COLUMN flow_session.quality_report IS '质检报告明细（JSON）';

CREATE INDEX idx_flow_session_recording_file ON flow_session(recording_file_id);