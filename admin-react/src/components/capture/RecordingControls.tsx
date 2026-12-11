import React, { useState, useRef, useCallback } from 'react';
import { Button } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';

export interface RecordingControlsProps {
  stream: MediaStream | null;
  onRecordingStart?: () => void;
  onRecordingStop?: (blob: Blob) => void;
  onUploadProgress?: (progress: number) => void;
  uploadUrl?: string;
  className?: string;
}

export const RecordingControls: React.FC<RecordingControlsProps> = ({
  stream,
  onRecordingStart,
  onRecordingStop,
  onUploadProgress,
  uploadUrl = '/api/capture/web/upload',
  className = '',
}) => {
  const [isRecording, setIsRecording] = useState(false);
  const [recordingTime, setRecordingTime] = useState(0);
  const [isUploading, setIsUploading] = useState(false);
  const [uploadProgress, setUploadProgress] = useState(0);

  const mediaRecorderRef = useRef<MediaRecorder | null>(null);
  const chunksRef = useRef<Blob[]>([]);
  const timerRef = useRef<number | null>(null);

  const formatTime = useCallback((seconds: number): string => {
    const mins = Math.floor(seconds / 60);
    const secs = seconds % 60;
    return `${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}`;
  }, []);

  const startRecording = useCallback(() => {
    if (!stream) {
      console.error('No stream available');
      return;
    }

    try {
      const mediaRecorder = new MediaRecorder(stream, {
        mimeType: 'video/webm;codecs=vp9',
      });

      chunksRef.current = [];

      mediaRecorder.ondataavailable = (event) => {
        if (event.data.size > 0) {
          chunksRef.current.push(event.data);
        }
      };

      mediaRecorder.onstop = async () => {
        const blob = new Blob(chunksRef.current, { type: 'video/webm' });
        chunksRef.current = [];
        
        onRecordingStop?.(blob);
        
        await uploadRecording(blob);
      };

      mediaRecorder.start(1000);
      mediaRecorderRef.current = mediaRecorder;
      setIsRecording(true);
      setRecordingTime(0);
      onRecordingStart?.();

      timerRef.current = setInterval(() => {
        setRecordingTime(prev => prev + 1);
      }, 1000);

    } catch (error) {
      console.error('Failed to start recording:', error);
    }
  }, [stream, onRecordingStop, onRecordingStart, uploadUrl]);

  const stopRecording = useCallback(() => {
    if (mediaRecorderRef.current && isRecording) {
      mediaRecorderRef.current.stop();
      setIsRecording(false);
      
      if (timerRef.current) {
        clearInterval(timerRef.current);
        timerRef.current = null;
      }
    }
  }, [isRecording]);

  const uploadRecording = async (blob: Blob) => {
    setIsUploading(true);
    setUploadProgress(0);

    try {
      const formData = new FormData();
      formData.append('file', blob, `recording-${Date.now()}.webm`);

      const xhr = new XMLHttpRequest();
      
      xhr.upload.addEventListener('progress', (event) => {
        if (event.lengthComputable) {
          const progress = Math.round((event.loaded / event.total) * 100);
          setUploadProgress(progress);
          onUploadProgress?.(progress);
        }
      });

      xhr.upload.addEventListener('load', () => {
        setIsUploading(false);
        setUploadProgress(100);
      });

      xhr.upload.addEventListener('error', () => {
        setIsUploading(false);
        console.error('Upload failed');
      });

      xhr.open('POST', uploadUrl);
      xhr.send(formData);

    } catch (error) {
      console.error('Upload error:', error);
      setIsUploading(false);
    }
  };

  const handleToggleRecording = () => {
    if (isRecording) {
      stopRecording();
    } else {
      startRecording();
    }
  };

  return (
    <div className={`recording-controls ${className}`}>
      <div className="flex items-center justify-between bg-white border rounded-lg p-4">
        <div className="flex items-center gap-4">
          {isRecording && (
            <>
              <div className="flex items-center gap-2">
                <span className="recording-indicator w-3 h-3 bg-red-500 rounded-full animate-pulse"></span>
                <Badge variant="destructive">录制中</Badge>
                <span className="recording-timer font-mono text-lg">{formatTime(recordingTime)}</span>
              </div>
            </>
          )}
          {isUploading && (
            <Badge variant="secondary">
              上传中... {uploadProgress}%
            </Badge>
          )}
        </div>

        <Button
          className={`record-button min-w-[120px] ${isRecording ? 'bg-red-500 hover:bg-red-600' : ''}`}
          onClick={handleToggleRecording}
          disabled={!stream || isUploading}
          variant={isRecording ? 'destructive' : 'default'}
        >
          {isRecording ? '停止录制' : '开始录制'}
        </Button>
      </div>
    </div>
  );
};
