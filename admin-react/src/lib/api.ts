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

export interface SessionInfo {
  sessionId: string;
  state: string;
  result?: string;
  customerName?: string;
  productCode?: string;
  qualityScore?: number;
  qualityPassed?: boolean;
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
    start: (sessionId: string, processId: string) =>
      request<{ sessionId: string; processId: string; currentNodeId: string; state: string }>(
        `/sessions/${encodeURIComponent(sessionId)}/start`,
        { method: 'POST', body: JSON.stringify({ processId }) },
      ),
    flowStatus: (sessionId: string) =>
      request<{
        sessionId: string;
        processId?: string;
        state?: string;
        currentNodeId?: string;
        history?: string[];
      }>(`/sessions/${encodeURIComponent(sessionId)}/flow`),
    advance: (sessionId: string) =>
      request<{
        sessionId: string;
        nodeId?: string;
        currentNodeId?: string;
        processState?: string;
        success?: boolean;
        errorMessage?: string;
      }>(`/sessions/${encodeURIComponent(sessionId)}/advance`, { method: 'POST' }),
  },
};