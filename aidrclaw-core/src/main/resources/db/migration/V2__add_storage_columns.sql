-- Phase 3: 存储插件域 - 扩展 storage_file 表（PostgreSQL 语法）
-- 添加存储后端、加密、归档相关字段

ALTER TABLE storage_file ADD COLUMN storage_backend VARCHAR(32) DEFAULT 'local';
ALTER TABLE storage_file ADD COLUMN bucket_name VARCHAR(128);
ALTER TABLE storage_file ADD COLUMN encrypted BOOLEAN DEFAULT FALSE;
ALTER TABLE storage_file ADD COLUMN encryption_key_id VARCHAR(64);
ALTER TABLE storage_file ADD COLUMN encrypted_iv VARCHAR(256);
ALTER TABLE storage_file ADD COLUMN compression VARCHAR(32) DEFAULT 'none';
ALTER TABLE storage_file ADD COLUMN retention_days INTEGER;
ALTER TABLE storage_file ADD COLUMN archived_at TIMESTAMP;
ALTER TABLE storage_file ADD COLUMN accessed_at TIMESTAMP;

COMMENT ON COLUMN storage_file.storage_backend IS '存储后端：local|minio';
COMMENT ON COLUMN storage_file.bucket_name IS 'MinIO bucket 名称';
COMMENT ON COLUMN storage_file.encrypted IS '是否加密';
COMMENT ON COLUMN storage_file.encryption_key_id IS '加密密钥 ID';
COMMENT ON COLUMN storage_file.encrypted_iv IS '加密 IV (base64)';
COMMENT ON COLUMN storage_file.compression IS '压缩算法：none|gzip';
COMMENT ON COLUMN storage_file.retention_days IS '保留天数';
COMMENT ON COLUMN storage_file.archived_at IS '归档时间';
COMMENT ON COLUMN storage_file.accessed_at IS '最后访问时间';

-- 添加索引
CREATE INDEX idx_storage_backend ON storage_file(storage_backend);
CREATE INDEX idx_encrypted ON storage_file(encrypted);
CREATE INDEX idx_archived_at ON storage_file(archived_at);