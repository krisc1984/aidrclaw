import React, { useState, useEffect, useRef } from 'react';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Button } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';
import { ScrollArea } from '@/components/ui/scroll-area';
import { Avatar, AvatarFallback } from '@/components/ui/avatar';
import { Send, Mic, MicOff, Sparkles } from 'lucide-react';
import type { ChatMessage, DialogNode, AgentState } from '@/types/agent';

export interface VirtualAgentInterfaceProps {
  sessionId: string;
  onException?: (exception: any) => void;
  className?: string;
}

export const VirtualAgentInterface: React.FC<VirtualAgentInterfaceProps> = ({
  sessionId,
  onException,
  className = '',
}) => {
  const [agentState, setAgentState] = useState<AgentState>({
    sessionId,
    currentNode: null,
    isRecording: false,
    isProcessing: false,
    exception: null,
    history: [],
  });

  const [inputText, setInputText] = useState('');
  const [isListening, setIsListening] = useState(false);
  const scrollAreaRef = useRef<HTMLDivElement>(null);
  const messagesEndRef = useRef<HTMLDivElement>(null);

  // 模拟对话树数据
  const mockDialogTree = {
    id: 'fund-risk-assessment',
    name: '基金风险评估对话',
    rootNodeId: 'greeting',
    nodes: {
      greeting: {
        id: 'greeting',
        type: 'MESSAGE' as const,
        content: '您好！我是您的智能理财顾问。今天我们将进行基金购买前的风险评估和双录流程。请问您之前购买过基金吗？',
        children: {
          yes: 'purchased-before',
          no: 'first-time-buyer',
        },
      },
      'purchased-before': {
        id: 'purchased-before',
        type: 'QUESTION' as const,
        content: '很好，您有一定的投资经验。请问您能理解基金投资可能存在本金损失的风险吗？',
        question: {
          expectedIntents: ['understand', 'dont-understand'],
          timeout: 30000,
          maxRetries: 2,
        },
        children: {
          understand: 'risk-disclosure',
          'dont-understand': 'explain-risk',
        },
      },
      'first-time-buyer': {
        id: 'first-time-buyer',
        type: 'MESSAGE' as const,
        content: '欢迎来到基金投资！作为新手投资者，我需要先为您解释一下基金投资的基本概念和风险。基金是一种集合投资工具，由专业基金经理管理，但投资仍然存在风险，包括可能的本金损失。',
        children: {
          continue: 'risk-disclosure',
        },
      },
      'explain-risk': {
        id: 'explain-risk',
        type: 'MESSAGE' as const,
        content: '让我详细解释一下：基金投资不同于银行存款，它的价值会随市场波动。您可能会获得收益，但也可能会损失部分或全部本金。您理解这个风险了吗？',
        children: {
          understand: 'risk-disclosure',
          'dont-understand': 'escalate-to-human',
        },
      },
      'risk-disclosure': {
        id: 'risk-disclosure',
        type: 'MESSAGE' as const,
        content: '根据监管要求，我需要向您进行风险揭示：市场有风险，投资需谨慎。基金过往业绩不代表其未来表现，投资者应当认真阅读基金合同、招募说明书等法律文件，了解基金的具体风险收益特征。',
        children: {
          acknowledge: 'suitability-assessment',
        },
      },
      'suitability-assessment': {
        id: 'suitability-assessment',
        type: 'QUESTION' as const,
        content: '接下来，我想了解您的投资目标。您希望这笔投资主要用于什么目的呢？',
        question: {
          expectedIntents: ['retirement', 'education', 'wealth-growth', 'short-term'],
        },
        children: {
          retirement: 'recommendation',
          education: 'recommendation',
          'wealth-growth': 'recommendation',
          'short-term': 'caution-short-term',
        },
      },
      'caution-short-term': {
        id: 'caution-short-term',
        type: 'MESSAGE' as const,
        content: '温馨提示：基金投资适合中长期持有。如果您短期内需要使用这笔资金，可能需要考虑其他更适合的理财产品。您确定要继续购买基金吗？',
        children: {
          continue: 'recommendation',
          stop: 'terminate',
        },
      },
      'escalate-to-human': {
        id: 'escalate-to-human',
        type: 'TERMINAL' as const,
        content: '我理解您可能还有疑问。让我为您转接专业的理财经理，他会为您详细解答。',
      },
      'recommendation': {
        id: 'recommendation',
        type: 'MESSAGE' as const,
        content: '根据您的风险承受能力和投资目标，我为您推荐 XX 成长混合型证券投资基金。该基金主要投资于具有良好成长性的上市公司股票，预期风险和收益中等偏上。您是否确认购买该基金产品？',
        children: {
          confirm: 'final-confirmation',
          'need-consider': 'consideration',
        },
      },
      'final-confirmation': {
        id: 'final-confirmation',
        type: 'QUESTION' as const,
        content: '最后确认：您已充分了解该基金产品的风险，并自愿购买。请问您是否确认购买？',
        question: {
          expectedIntents: ['confirm', 'cancel'],
        },
        children: {
          confirm: 'purchase-success',
          cancel: 'consideration',
        },
      },
      'purchase-success': {
        id: 'purchase-success',
        type: 'TERMINAL' as const,
        content: '感谢您的确认！您的购买申请已提交。稍后您将收到确认短信。本次双录到此结束，祝您投资顺利！',
      },
      'consideration': {
        id: 'consideration',
        type: 'TERMINAL' as const,
        content: '没关系，投资需要谨慎考虑。您可以先了解一下其他产品，或者与您的家人商量后再做决定。如有任何疑问，随时联系我。',
      },
      terminate: {
        id: 'terminate',
        type: 'TERMINAL' as const,
        content: '感谢您的时间。如果您改变主意，随时可以重新发起双录流程。',
      },
    },
  };

  // 滚动到底部
  const scrollToBottom = () => {
    messagesEndRef.current?.scrollIntoView({ behavior: 'smooth' });
  };

  useEffect(() => {
    scrollToBottom();
  }, [agentState.history]);

  // 模拟发送消息
  const handleSendMessage = async (text: string = inputText) => {
    if (!text.trim() || agentState.isProcessing) return;

    // 添加用户消息
    const userMessage: ChatMessage = {
      id: `user-${Date.now()}`,
      role: 'customer',
      text: text.trim(),
      timestamp: new Date(),
    };

    setAgentState(prev => ({
      ...prev,
      history: [...prev.history, userMessage],
      isProcessing: true,
    }));

    setInputText('');

    // 模拟 Agent 响应
    setTimeout(() => {
      const agentMessage: ChatMessage = {
        id: `agent-${Date.now()}`,
        role: 'agent',
        text: '感谢您的回复。',
        timestamp: new Date(),
      };

      setAgentState(prev => ({
        ...prev,
        history: [...prev.history, agentMessage],
        isProcessing: false,
      }));
    }, 1000);
  };

  // 模拟语音输入
  const handleVoiceInput = () => {
    setIsListening(!isListening);
    // 实际应用中会集成语音识别
  };

  // 开始双录流程
  useEffect(() => {
    // 模拟加载对话树
    const greetingNode = mockDialogTree.nodes[mockDialogTree.rootNodeId];
    setAgentState(prev => ({
      ...prev,
      currentNode: greetingNode,
    }));
  }, []);

  return (
    <Card className={className}>
      <CardHeader className="border-b bg-gradient-to-r from-blue-50 to-purple-50">
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-3">
            <div className="relative">
              <Avatar className="w-12 h-12">
                <AvatarFallback className="bg-gradient-to-br from-blue-500 to-purple-600 text-white">
                  <Sparkles className="w-6 h-6" />
                </AvatarFallback>
              </Avatar>
              <Badge className="absolute -top-1 -right-1 bg-green-500">在线</Badge>
            </div>
            <div>
              <CardTitle className="text-lg">智能理财顾问</CardTitle>
              <p className="text-sm text-gray-600">会话 ID: {sessionId}</p>
            </div>
          </div>
          <Badge variant={agentState.isRecording ? 'destructive' : 'secondary'}>
            {agentState.isRecording ? '录制中' : '未录制'}
          </Badge>
        </div>
      </CardHeader>

      <CardContent className="p-0">
        <div className="flex flex-col h-[600px]">
          {/* 消息列表 */}
          <ScrollArea className="flex-1 p-4" ref={scrollAreaRef}>
            <div className="space-y-4">
              {agentState.history.map((message) => (
                <div
                  key={message.id}
                  className={`flex items-start gap-3 ${
                    message.role === 'customer' ? 'flex-row-reverse' : ''
                  }`}
                >
                  <Avatar className={message.role === 'customer' ? 'bg-green-500' : 'bg-blue-500'}>
                    <AvatarFallback className="text-white">
                      {message.role === 'customer' ? '我' : 'AI'}
                    </AvatarFallback>
                  </Avatar>
                  <div
                    className={`max-w-[70%] rounded-lg p-3 ${
                      message.role === 'customer'
                        ? 'bg-green-100 ml-auto'
                        : 'bg-gray-100'
                    }`}
                  >
                    <p className="text-sm">{message.text}</p>
                    <p className="text-xs text-gray-500 mt-1">
                      {message.timestamp.toLocaleTimeString()}
                    </p>
                  </div>
                </div>
              ))}
              <div ref={messagesEndRef} />
            </div>
          </ScrollArea>

          {/* 输入区域 */}
          <div className="border-t p-4 bg-white">
            <div className="flex items-center gap-2">
              <Button
                variant="outline"
                onClick={handleVoiceInput}
                className={isListening ? 'text-red-500' : ''}
              >
                {isListening ? <MicOff className="w-5 h-5" /> : <Mic className="w-5 h-5" />}
              </Button>
              <input
                type="text"
                value={inputText}
                onChange={(e) => setInputText(e.target.value)}
                onKeyPress={(e) => e.key === 'Enter' && handleSendMessage()}
                placeholder="输入您的回复..."
                className="flex-1 border rounded-lg px-4 py-2 focus:outline-none focus:ring-2 focus:ring-blue-500"
                disabled={agentState.isProcessing}
              />
              <Button
                onClick={() => handleSendMessage()}
                disabled={!inputText.trim() || agentState.isProcessing}
              >
                <Send className="w-5 h-5" />
              </Button>
            </div>
            {isListening && (
              <div className="mt-2 text-center text-sm text-gray-600">
                正在聆听...（模拟语音识别）
              </div>
            )}
          </div>
        </div>
      </CardContent>
    </Card>
  );
};
