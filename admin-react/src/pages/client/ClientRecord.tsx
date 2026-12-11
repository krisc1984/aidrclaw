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
  const [idCardFile, setIdCardFile] = useState<File | null>(null);
  const [selfieFile, setSelfieFile] = useState<File | null>(null);
  const [answerFile, setAnswerFile] = useState<File | null>(null);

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

  /** 上传身份证照与自拍，作为身份核验节点（face 插件）的入参 */
  const verifyIdentity = async () => {
    if (!sessionId) {
      return;
    }
    if (!idCardFile || !selfieFile) {
      setNotice('请先选择身份证照和自拍照片');
      return;
    }
    setBusy(true);
    setNotice(null);
    try {
      const idCard = await api.sessions.uploadAsset(sessionId, idCardFile, 'id-card', idCardFile.name);
      const selfie = await api.sessions.uploadAsset(sessionId, selfieFile, 'selfie', selfieFile.name);

      const inputs = { image1FileId: idCard.fileId, image2FileId: selfie.fileId };

      // 流程没启动就先启动（start 只建实例，真正执行在 advance）
      if (!flowStatus?.currentNodeId) {
        const processId = pickProcessId();
        if (!processId) {
          setNotice('后端没有可用流程定义');
          return;
        }
        await api.sessions.start(sessionId, processId, inputs);
      }

      const result = await api.sessions.advance(sessionId, inputs);
      setFlowStatus(await api.sessions.flowStatus(sessionId));
      setSession(await api.sessions.get(sessionId));
      if (result.success === false) {
        setNotice(`身份核验未通过：${result.errorMessage ?? '人脸比对失败'}`);
      } else {
        setNotice('身份核验通过，流程已进入下一环节');
      }
    } catch (e) {
      setNotice(e instanceof Error ? e.message : '身份核验失败');
    } finally {
      setBusy(false);
    }
  };

  /** 上传客户应答音频并推进：ASR 节点要求入参名为 audioData，用显式 {fileId} 映射 */
  const submitAnswerAudio = async () => {
    if (!sessionId || !answerFile) {
      setNotice('请先选择客户应答音频文件');
      return;
    }
    setBusy(true);
    setNotice(null);
    try {
      const asset = await api.sessions.uploadAsset(sessionId, answerFile, 'audio', answerFile.name);
      const inputs = { audioData: { fileId: asset.fileId } };
      const result = await api.sessions.advance(sessionId, inputs);
      setFlowStatus(await api.sessions.flowStatus(sessionId));
      setSession(await api.sessions.get(sessionId));
      if (result.success === false) {
        setNotice(`应答识别未通过：${result.errorMessage ?? 'ASR 节点返回失败'}`);
      } else {
        setNotice('应答已识别，流程已推进到下一环节');
      }
    } catch (e) {
      setNotice(e instanceof Error ? e.message : '上传应答音频失败');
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

  const handleRecordingStop = async (blob: Blob) => {
    setIsRecording(false);
    if (!sessionId) {
      return;
    }
    setBusy(true);
    setNotice(null);
    try {
      const saved = await api.sessions.uploadRecording(sessionId, blob, `recording-${sessionId}.webm`);
      setNotice(`录制已上传：${(saved.fileSize / 1024).toFixed(1)} KB（可回放）`);
      setSession(await api.sessions.get(sessionId));
    } catch (e) {
      setNotice(e instanceof Error ? e.message : '上传录制文件失败');
    } finally {
      setBusy(false);
    }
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

            {/* 身份核验：上传两张照片交给 face 插件比对 */}
            <div className="bg-white rounded-lg shadow p-4 space-y-3">
              <h3 className="font-semibold">身份核验</h3>
              <p className="text-sm text-gray-600">
                上传身份证照片与本人自拍，后端会以
                <code className="mx-1">image1FileId / image2FileId</code>
                作为「身份核验」节点入参执行人脸比对。
              </p>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <label className="text-sm">
                  <span className="block mb-1 text-gray-700">身份证照片</span>
                  <input
                    type="file"
                    accept="image/*"
                    className="block w-full text-sm"
                    onChange={e => setIdCardFile(e.target.files?.[0] ?? null)}
                  />
                </label>
                <label className="text-sm">
                  <span className="block mb-1 text-gray-700">本人自拍</span>
                  <input
                    type="file"
                    accept="image/*"
                    className="block w-full text-sm"
                    onChange={e => setSelfieFile(e.target.files?.[0] ?? null)}
                  />
                </label>
              </div>
              <Button size="sm" onClick={() => void verifyIdentity()} disabled={busy}>
                {busy ? '核验中…' : '上传并核验'}
              </Button>
            </div>

            {/* 客户应答：音频走 ASR 节点做语音识别 */}
            <div className="bg-white rounded-lg shadow p-4 space-y-3">
              <h3 className="font-semibold">客户应答（语音识别）</h3>
              <p className="text-sm text-gray-600">
                流程走到「客户应答」环节时，上传客户回答的风险确认语音，后端以
                <code className="mx-1">audioData</code>
                作为 ASR 节点入参转写文本，置信度 ≥ 0.8 才会继续。
              </p>
              <input
                type="file"
                accept="audio/*"
                className="block w-full text-sm"
                onChange={e => setAnswerFile(e.target.files?.[0] ?? null)}
              />
              <Button size="sm" onClick={() => void submitAnswerAudio()} disabled={busy}>
                {busy ? '识别中…' : '上传应答音频并推进'}
              </Button>
            </div>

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