/**
 * 后端 API 客户端
 *
 * 所有接口返回 { code, message, data }，code === 0 表示成功。
 * 开发期由 Vite 代理把 /api 转发到 http://localhost:8080。
 */

export interface ApiEnvelope<T> {
  code: number;
  message: string;
  data: T;
}

export class ApiError extends Error {
  status: number;

  constructor(message: string, status: number) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
  }
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(`/api${path}`, {
    headers: { 'Content-Type': 'application/json' },
    ...init,
  });

  const text = await response.text();
  let payload: ApiEnvelope<T> | null = null;
  try {
    payload = text ? (JSON.parse(text) as ApiEnvelope<T>) : null;
  } catch {
    throw new ApiError(`响应不是合法 JSON（HTTP ${response.status}）`, response.status);
  }

  if (!response.ok) {
    throw new ApiError(payload?.message ?? `请求失败（HTTP ${response.status}）`, response.status);
  }
  if (!payload || payload.code !== 0) {
    throw new ApiError(payload?.message ?? '接口返回失败', response.status);
  }
  return payload.data;
}

export interface PluginInfo {
  pluginId: string;
  name: string;
  version: string;
  description: string;
  enabled: boolean;
}

export interface FlowSummary {
  processId: string;
  name: string;
  version: string;
  description: string;
  nodeCount: number;
}

export interface FlowNodeInfo {
  nodeId: string;
  name: string;
  nodeType: string;
  plugin?: string;
  timeout?: number;
  maxRetries?: number;
}

export interface FlowDetail extends FlowSummary {
  nodes: FlowNodeInfo[];
}

export interface ViolationInfo {
  type?: string;
  word?: string;
  content?: string;
  description?: string;
  timestamp?: number;
  [key: string]: unknown;
}

export interface QualityReportInfo {
  score?: number;
  passed?: boolean;
  reason?: string;
  violations?: ViolationInfo[];
  sessionId?: string;
  timestamp?: number;
}

export type QualityState = 'PENDING' | 'PASSED' | 'FAILED' | 'SKIPPED';

/** 人工复核状态：只有质检给出明确结论才有复核 */
export type ReviewState = 'PENDING' | 'APPROVED' | 'REJECTED';

export interface SessionInfo {
  sessionId: string;
  state: string;
  result?: string;
  customerName?: string;
  productCode?: string;
  qualityScore?: number;
  qualityPassed?: boolean;
  /** 质检状态：没质检 / 通过 / 不通过 / 不适用 */
  qualityState?: QualityState;
  qualityReason?: string;
  violationCount?: number;
  qualityReport?: QualityReportInfo;
  /** 人工复核状态、意见、复核人与时间 */
  reviewState?: ReviewState;
  reviewComment?: string | null;
  reviewer?: string | null;
  reviewedAt?: string | null;
  hasRecording?: boolean;
  recordingSize?: number;
  playUrl?: string | null;
  startTime?: string;
  endTime?: string;
  durationSeconds?: number;
}

export const api = {
  plugins: {
    list: () => request<PluginInfo[]>('/plugins'),
    setEnabled: (pluginId: string, enabled: boolean) =>
      request<{ pluginId: string; enabled: boolean; persistent: boolean }>(
        `/plugins/${encodeURIComponent(pluginId)}/enabled`,
        { method: 'PATCH', body: JSON.stringify({ enabled }) },
      ),
  },
  flows: {
    list: () => request<FlowSummary[]>('/flows'),
    detail: (processId: string) => request<FlowDetail>(`/flows/${encodeURIComponent(processId)}`),
  },
  sessions: {
    list: () => request<SessionInfo[]>('/sessions'),
    get: (sessionId: string) => request<SessionInfo>(`/sessions/${encodeURIComponent(sessionId)}`),
    create: (payload: { customerName?: string; productCode?: string; sessionId?: string }) =>
      request<SessionInfo>('/sessions', { method: 'POST', body: JSON.stringify(payload) }),
    start: (sessionId: string, processId: string, inputs?: Record<string, unknown>) =>
      request<{ sessionId: string; processId: string; currentNodeId: string; state: string }>(
        `/sessions/${encodeURIComponent(sessionId)}/start`,
        { method: 'POST', body: JSON.stringify({ processId, inputs }) },
      ),
    flowStatus: (sessionId: string) =>
      request<{
        sessionId: string;
        processId?: string;
        state?: string;
        currentNodeId?: string;
        history?: string[];
      }>(`/sessions/${encodeURIComponent(sessionId)}/flow`),
    advance: (sessionId: string, inputs?: Record<string, unknown>) =>
      request<{
        sessionId: string;
        nodeId?: string;
        currentNodeId?: string;
        processState?: string;
        success?: boolean;
        errorMessage?: string;
      }>(`/sessions/${encodeURIComponent(sessionId)}/advance`, {
        method: 'POST',
        body: JSON.stringify({ inputs }),
      }),
    inspect: (sessionId: string) =>
      request<{
        sessionId: string;
        qualityState: QualityState;
        score: number | null;
        passed: boolean | null;
        reason?: string;
        violations?: ViolationInfo[];
      }>(`/sessions/${encodeURIComponent(sessionId)}/inspect`, { method: 'POST' }),
    /** 提交人工复核结论：decision 为 approve / reject */
    review: (sessionId: string, decision: 'approve' | 'reject', comment?: string, reviewer?: string) =>
      request<{
        sessionId: string;
        qualityState: QualityState;
        qualityScore: number | null;
        reviewState: ReviewState;
        reviewComment: string | null;
        reviewer: string | null;
        reviewedAt: string | null;
      }>(`/sessions/${encodeURIComponent(sessionId)}/review`, {
        method: 'POST',
        body: JSON.stringify({ decision, comment, reviewer }),
      }),
    /** 上传录制文件（multipart，不能带 JSON 头） */
    uploadRecording: async (sessionId: string, file: Blob, filename?: string) => {
      const form = new FormData();
      form.append('file', file, filename ?? 'recording.webm');
      const response = await fetch(`/api/sessions/${encodeURIComponent(sessionId)}/recording`, {
        method: 'POST',
        body: form,
      });
      const payload = (await response.json()) as ApiEnvelope<{
        sessionId: string;
        fileId: number;
        fileSize: number;
        fileHash: string;
        playUrl: string;
      }>;
      if (!response.ok || payload.code !== 0) {
        throw new ApiError(payload?.message ?? `上传失败（HTTP ${response.status}）`, response.status);
      }
      return payload.data;
    },
    recordingUrl: (sessionId: string) => `/api/sessions/${encodeURIComponent(sessionId)}/recording`,
    /** 上传会话附件（身份证照、自拍、音频），返回 fileId 供节点入参使用 */
    uploadAsset: async (sessionId: string, file: Blob, type: string, filename?: string) => {
      const form = new FormData();
      form.append('file', file, filename ?? 'asset');
      form.append('type', type);
      const response = await fetch(`/api/sessions/${encodeURIComponent(sessionId)}/assets`, {
        method: 'POST',
        body: form,
      });
      const payload = (await response.json()) as ApiEnvelope<{
        sessionId: string;
        fileId: number;
        fileSize: number;
        fileHash: string;
        type: string;
      }>;
      if (!response.ok || payload.code !== 0) {
        throw new ApiError(payload?.message ?? `上传失败（HTTP ${response.status}）`, response.status);
      }
      return payload.data;
    },
  },
};