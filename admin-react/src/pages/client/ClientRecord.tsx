import { useParams } from 'react-router-dom';
import { useCallback, useEffect, useState } from 'react';
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert';
import { AlertCircle } from 'lucide-react';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { VirtualAgentInterface } from '@/components/capture/VirtualAgentInterface';
import { WebRTCPreview } from '@/components/capture/WebRTCPreview';
import { RecordingControls } from '@/components/capture/RecordingControls';
import { api, FlowSummary, SessionInfo } from '@/lib/api';

interface FlowStatus {
  processId?: string;
  state?: string;
  currentNodeId?: string;
  history?: string[];
}

export const ClientRecord = () => {
  const { sessionId } = useParams<{ sessionId: string }>();
  const [stream, setStream] = useState<MediaStream | null>(null);
  const [isRecording, setIsRecording] = useState(false);

  const [session, setSession] = useState<SessionInfo | null>(null);
  const [flows, setFlows] = useState<FlowSummary[]>([]);
  const [flowStatus, setFlowStatus] = useState<FlowStatus | null>(null);
  const [nodeName, setNodeName] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);

  // 会话详情 + 可用流程定义
  useEffect(() => {
    if (!sessionId) {
      return;
    }
    api.sessions
      .get(sessionId)
      .then(setSession)
      .catch(e => setNotice(e instanceof Error ? e.message : '加载会话失败'));

    api.flows
      .list()
      .then(setFlows)
      .catch(() => setFlows([]));

    // 页面刷新后可能已有运行中的流程实例，取一次状态（失败属正常，说明还没启动）
    api.sessions
      .flowStatus(sessionId)
      .then(setFlowStatus)
      .catch(() => setFlowStatus(null));
  }, [sessionId]);

  // 当前节点 ID 映射成中文名
  useEffect(() => {
    if (!flowStatus?.processId || !flowStatus.currentNodeId) {
      setNodeName(null);
      return;
    }
    api.flows
      .detail(flowStatus.processId)
      .then(detail => {
        const node = detail.nodes.find(item => item.nodeId === flowStatus.currentNodeId);
        setNodeName(node?.name ?? flowStatus.currentNodeId ?? null);
      })
      .catch(() => setNodeName(flowStatus.currentNodeId ?? null));
  }, [flowStatus?.processId, flowStatus?.currentNodeId]);

  const pickProcessId = useCallback(() => {
    if (!flows.length) {
      return '';
    }
    const expected = session?.productCode ? `${session.productCode}-product-recording` : '';
    const matched = flows.find(flow => flow.processId === expected);
    return matched?.processId ?? flows[0].processId;
  }, [flows, session?.productCode]);

  const startFlow = async () => {
    if (!sessionId) {
      return;
    }
    const processId = pickProcessId();
    if (!processId) {
      setNotice('后端没有可用流程定义');
      return;
    }
    setBusy(true);
    setNotice(null);
    try {
      const started = await api.sessions.start(sessionId, processId);
      setFlowStatus({ processId: started.processId, currentNodeId: started.currentNodeId });
      setSession(current => (current ? { ...current, state: started.state } : current));
    } catch (e) {
      setNotice(e instanceof Error ? e.message : '启动流程失败');
    } finally {
      setBusy(false);
    }
  };

  const advanceNode = async () => {
    if (!sessionId) {
      return;
    }
    setBusy(true);
    setNotice(null);
    try {
      const result = await api.sessions.advance(sessionId);
      setFlowStatus(await api.sessions.flowStatus(sessionId));
      if (result.success === false) {
        setNotice(
          `「${nodeName ?? result.nodeId ?? '当前节点'}」执行未通过：${
            result.errorMessage ?? '节点返回失败'
          }（流程将按重试规则停留或转入人工复核）`,
        );
      }
    } catch (e) {
      setNotice(e instanceof Error ? e.message : '推进节点失败');
    } finally {
      setBusy(false);
    }
  };

  const handleStreamReady = (newStream: MediaStream) => {
    setStream(newStream);
  };

  const handleStreamError = (error: Error) => {
    console.error('Stream error:', error);
  };

  const handleRecordingStart = () => {
    setIsRecording(true);
    // 录制开始时若流程还没启动，顺手启动
    if (!flowStatus?.currentNodeId) {
      void startFlow();
    }
  };

  const handleRecordingStop = (blob: Blob) => {
    setIsRecording(false);
    console.log('Recording stopped, blob size:', blob.size);
    // 实际应用中会上传到服务器
  };

  return (
    <div className="min-h-screen bg-gray-50">
      <header className="bg-white border-b p-4 sticky top-0 z-10">
        <div className="max-w-7xl mx-auto flex items-center justify-between gap-4">
          <div>
            <h1 className="text-xl font-bold">智能双录系统</h1>
            <p className="text-sm text-gray-600">会话：{sessionId}</p>
          </div>
          <div className="flex items-center gap-3">
            {session && (
              <Badge variant={session.state === 'ERROR' ? 'destructive' : 'default'}>
                会话 {session.state}
              </Badge>
            )}
            {nodeName && <Badge variant="default">当前环节：{nodeName}</Badge>}
            {!flowStatus?.currentNodeId ? (
              <Button size="sm" onClick={() => void startFlow()} disabled={busy}>
                {busy ? '启动中…' : '启动流程'}
              </Button>
            ) : (
              <Button size="sm" variant="outline" onClick={() => void advanceNode()} disabled={busy}>
                {busy ? '推进中…' : '下一环节'}
              </Button>
            )}
          </div>
        </div>
      </header>

      <main className="max-w-7xl mx-auto p-6">
        {notice && (
          <div className="mb-4 rounded-md border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-800">
            {notice}
          </div>
        )}

        {/* 欢迎提示 */}
        <Alert className="mb-6">
          <AlertCircle className="h-4 w-4" />
          <AlertTitle>欢迎参加双录</AlertTitle>
          <AlertDescription>
            请按照虚拟坐席的指引完成双录流程，整个过程将被录音录像
          </AlertDescription>
        </Alert>

        <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
          {/* 左侧：摄像头预览和录制控制 */}
          <div className="space-y-4">
            <div className="bg-white rounded-lg shadow p-4">
              <h2 className="text-lg font-semibold mb-4">摄像头预览</h2>
              <WebRTCPreview
                video
                audio
                qualityPreset="hd"
                onStreamReady={handleStreamReady}
                onStreamError={handleStreamError}
              />
            </div>

            <RecordingControls
              stream={stream}
              onRecordingStart={handleRecordingStart}
              onRecordingStop={handleRecordingStop}
            />

            {/* 录制说明 */}
            <div className="bg-blue-50 border border-blue-200 rounded-lg p-4">
              <h3 className="font-semibold text-blue-900 mb-2">录制说明</h3>
              <ul className="text-sm text-blue-800 space-y-1">
                <li>• 请确保摄像头和麦克风已开启</li>
                <li>• 请在安静、光线充足的环境中进行</li>
                <li>• 录制过程中请保持面部清晰可见</li>
                <li>• 按照虚拟坐席的指引回答问题</li>
              </ul>
            </div>
          </div>

          {/* 右侧：虚拟坐席界面 */}
          <div>
            <VirtualAgentInterface
              sessionId={sessionId || ''}
              className="h-full"
            />
          </div>
        </div>
      </main>
    </div>
  );
};