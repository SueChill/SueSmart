<script setup>
import { computed, nextTick, onMounted, ref } from "vue";
import {
  archiveConversation,
  createConversation,
  listConversations,
  listMessages,
  streamChat
} from "./api/chat";
import ChatComposer from "./components/ChatComposer.vue";
import ChatHeader from "./components/ChatHeader.vue";
import ChatMessage from "./components/ChatMessage.vue";
import Sidebar from "./components/Sidebar.vue";

const conversationId = ref("");
const conversations = ref([]);
const messages = ref([]);
const isSending = ref(false);
const status = ref("准备就绪");
const chatLog = ref(null);
let stopCurrentStream = null;

const hasMessages = computed(() => messages.value.length > 0);

function scrollToBottom() {
  nextTick(() => {
    if (chatLog.value) {
      chatLog.value.scrollTop = chatLog.value.scrollHeight;
    }
  });
}

async function initConversation() {
  try {
    // 启动时优先恢复上次会话；没有历史会话时才让后端创建一个新会话。
    conversations.value = await listConversations();
    const existing = localStorage.getItem("conversationId");
    let active = conversations.value.find((conversation) => conversation.conversationId === existing)
            || conversations.value[0];
    if (!active) {
      active = await createConversation();
      conversations.value = [active];
    }
    await switchConversation(active.conversationId);
  } catch (error) {
    addMessage("system", `会话初始化失败：${error.message}`);
    status.value = "请求失败";
  }
}

function addMessage(role, content, options = {}) {
  const message = {
    id: `${role}-${Date.now()}-${Math.random()}`,
    role,
    content,
    ...options
  };
  messages.value.push(message);
  scrollToBottom();
  // 返回数组里的响应式对象，后续 token 追加才能触发页面更新。
  return messages.value[messages.value.length - 1];
}

function updateAssistantMessage(message, token) {
  message.pending = false;
  message.content += token;
  scrollToBottom();
}

async function newChat() {
  // 切换会话前先关闭还没结束的 SSE，避免旧回答继续写入新会话。
  stopCurrentStream?.();
  stopCurrentStream = null;
  try {
    // 会话 ID 统一由后端生成，前端只负责保存当前选中的 ID。
    const conversation = await createConversation();
    conversations.value = [conversation, ...conversations.value];
    await switchConversation(conversation.conversationId);
    status.value = "已创建新会话";
    isSending.value = false;
  } catch (error) {
    addMessage("system", `创建会话失败：${error.message}`);
    status.value = "请求失败";
  }
}

async function switchConversation(id) {
  // 切换会话时先关闭旧 SSE，避免旧会话的 token 继续写到新页面。
  stopCurrentStream?.();
  stopCurrentStream = null;
  conversationId.value = id;
  localStorage.setItem("conversationId", id);
  isSending.value = false;
  status.value = "准备就绪";
  messages.value = mapStoredMessages(await listMessages(id));
}

async function archiveConversationById(id) {
  if (!id) {
    return;
  }
  try {
    // 前端叫“删除”，后端实际做软归档：保留 Redis 历史数据，只从会话列表移除。
    await archiveConversation(id);
    conversations.value = conversations.value.filter(
            (conversation) => conversation.conversationId !== id
    );
    if (id === conversationId.value) {
      if (conversations.value.length > 0) {
        await switchConversation(conversations.value[0].conversationId);
      } else {
        await newChat();
      }
    }
  } catch (error) {
    addMessage("system", `删除会话失败：${error.message}`);
  }
}

function refreshConversationPreview(userMessage, assistantAnswer = "") {
  // 流式接口结束前先乐观更新侧边栏预览，结束后再用模型回答覆盖预览。
  conversations.value = conversations.value.map((conversation) => {
    if (conversation.conversationId !== conversationId.value) {
      return conversation;
    }
    return {
      ...conversation,
      title: conversation.title === "新会话" ? userMessage.slice(0, 18) : conversation.title,
      lastMessagePreview: assistantAnswer || userMessage,
      updatedAt: new Date().toISOString()
    };
  }).sort((left, right) => new Date(right.updatedAt) - new Date(left.updatedAt));
}

function mapStoredMessages(storedMessages) {
  // 历史记录里会有工具执行结果；页面聊天流先只展示用户、模型和系统消息。
  return storedMessages
          .filter((message) => ["USER", "AI", "SYSTEM"].includes(message.role))
          .map((message) => ({
            id: message.messageId,
            role: message.role === "USER" ? "user" : message.role === "AI" ? "assistant" : "system",
            content: message.content || "",
            pending: false
          }));
}

function sendMessage(content) {
  const id = conversationId.value.trim();
  if (!id) {
    addMessage("system", "缺少会话 ID，请先创建新会话。");
    return;
  }

  localStorage.setItem("conversationId", id);
  addMessage("user", content);
  refreshConversationPreview(content);
  // 先创建一条空 AI 消息，后续 token 到达时逐步追加内容。
  const assistantMessage = addMessage("assistant", "", { pending: true });
  isSending.value = true;
  status.value = "正在生成";

  stopCurrentStream = streamChat({
    conversationId: id,
    message: content,
    onToken(token) {
      updateAssistantMessage(assistantMessage, token);
    },
    onDone(finalAnswer) {
      assistantMessage.pending = false;
      if (!assistantMessage.content && finalAnswer) {
        assistantMessage.content = finalAnswer;
      }
      isSending.value = false;
      status.value = "准备就绪";
      stopCurrentStream = null;
      refreshConversationPreview(content, assistantMessage.content);
      scrollToBottom();
    },
    onError(error) {
      assistantMessage.pending = false;
      assistantMessage.content = assistantMessage.content || error;
      isSending.value = false;
      status.value = "请求失败";
      stopCurrentStream = null;
      scrollToBottom();
    }
  });
}

onMounted(initConversation);
</script>

<template>
  <div class="app">
    <Sidebar
      :conversation-id="conversationId"
      :conversations="conversations"
      @new-chat="newChat"
      @select-conversation="switchConversation"
      @archive-conversation="archiveConversationById"
    />

    <main class="chat-shell">
      <ChatHeader :status="status" />

      <section ref="chatLog" class="chat-log" aria-live="polite">
        <div v-if="!hasMessages" class="welcome">
          <h2>有什么想问的？</h2>
        </div>

        <ChatMessage
          v-for="message in messages"
          :key="message.id"
          :message="message"
        />
      </section>

      <ChatComposer :disabled="isSending" @send="sendMessage" />
    </main>
  </div>
</template>
