async function requestJson(url, options) {
  // 普通 JSON 接口统一走这里；SSE 流式接口单独用 EventSource。
  const response = await fetch(url, options);
  if (!response.ok) {
    throw new Error(`请求失败：${response.status}`);
  }
  return response.json();
}

export function createConversation() {
  return requestJson("/ai/conversations", { method: "POST" });
}

export function listConversations() {
  return requestJson("/ai/conversations");
}

export function listMessages(conversationId) {
  return requestJson(`/ai/conversations/${conversationId}/messages`);
}

export async function archiveConversation(conversationId) {
  // 页面展示为删除会话；接口使用 archive，表示后端不会物理删除 Redis 历史。
  const response = await fetch(`/ai/conversations/${conversationId}/archive`, { method: "POST" });
  if (!response.ok) {
    throw new Error(`请求失败：${response.status}`);
  }
}

export function streamChat({ conversationId, message, onToken, onDone, onError }) {
  const params = new URLSearchParams({ conversationId, message });
  // conversationId 不展示给用户，但请求必须带上，后端用它定位会话记忆。
  const source = new EventSource(`/ai/chat?${params}`);

  source.addEventListener("token", (event) => {
    onToken(event.data);
  });

  source.addEventListener("done", (event) => {
    source.close();
    onDone(event.data || "");
  });

  source.addEventListener("chat-error", (event) => {
    source.close();
    onError(event.data || "模型调用失败");
  });

  source.onerror = () => {
    if (source.readyState === EventSource.CLOSED) {
      return;
    }
    source.close();
    onError("连接中断");
  };

  return () => source.close();
}
