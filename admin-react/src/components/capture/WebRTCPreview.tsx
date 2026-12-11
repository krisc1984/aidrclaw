import React, { useRef, useEffect } from 'react';
import { useWebRTC, UseWebRTCOptions } from '@/hooks/useWebRTC';
import { Button } from '@/components/ui/button';

export interface WebRTCPreviewProps extends UseWebRTCOptions {
  onStreamReady?: (stream: MediaStream) => void;
  onStreamError?: (error: Error) => void;
  className?: string;
  videoRef?: React.RefObject<HTMLVideoElement>;
}

export const WebRTCPreview: React.FC<WebRTCPreviewProps> = ({
  onStreamReady,
  onStreamError,
  className = '',
  videoRef,
  ...options
}) => {
  const localVideoRef = useRef<HTMLVideoElement>(null);
  const resolvedVideoRef = videoRef || localVideoRef;

  const {
    stream,
    error,
    isRequesting,
    hasPermission,
    startCapture,
    stopCapture,
  } = useWebRTC({
    ...options,
    onStreamReady,
    onStreamError,
  });

  useEffect(() => {
    console.log('WebRTCPreview: stream changed, hasVideoRef:', !!resolvedVideoRef.current, 'hasStream:', !!stream);
    if (resolvedVideoRef.current && stream) {
      resolvedVideoRef.current.srcObject = stream;
      console.log('WebRTCPreview: srcObject set successfully');
    }
  }, [stream, resolvedVideoRef]);

  const handleStartClick = async () => {
    await startCapture();
  };

  const handleStopClick = () => {
    stopCapture();
  };

  if (error) {
    return (
      <div className={`webrtc-preview error ${className}`}>
        <div className="bg-red-50 border border-red-200 rounded-lg p-4">
          <div className="flex items-center gap-2">
            <span className="text-red-500">⚠️</span>
            <p className="text-red-700 font-medium">{error}</p>
          </div>
          <Button onClick={handleStartClick} variant="outline" className="mt-3">
            重新尝试
          </Button>
        </div>
      </div>
    );
  }

  if (isRequesting) {
    return (
      <div className={`webrtc-preview requesting ${className}`}>
        <div className="bg-gray-50 rounded-lg p-8 text-center">
          <div className="animate-spin w-8 h-8 border-4 border-blue-500 border-t-transparent rounded-full mx-auto mb-4"></div>
          <p className="text-gray-600">正在请求摄像头权限...</p>
        </div>
      </div>
    );
  }

  if (!hasPermission) {
    return (
      <div className={`webrtc-preview no-permission ${className}`}>
        <div className="bg-gray-50 rounded-lg p-8 text-center">
          <div className="text-4xl mb-4">📷</div>
          <p className="text-gray-600 mb-4">摄像头未启动</p>
          <Button onClick={handleStartClick}>
            开始摄像头
          </Button>
        </div>
      </div>
    );
  }

  return (
    <div className={`webrtc-preview active ${className}`}>
      <div className="relative bg-black rounded-lg overflow-hidden" style={{ minHeight: '320px' }}>
        <video
          ref={resolvedVideoRef}
          autoPlay
          playsInline
          muted
          className="w-full h-full object-cover"
          style={{ aspectRatio: '16/9', minHeight: '320px' }}
        />
        <div className="absolute bottom-0 left-0 right-0 p-3 bg-gradient-to-t from-black/60 to-transparent">
          <Button onClick={handleStopClick} variant="destructive" size="sm">
            停止摄像头
          </Button>
        </div>
      </div>
    </div>
  );
};
