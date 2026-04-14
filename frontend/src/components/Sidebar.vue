<script setup>
defineProps({
  conversationId: {
    type: String,
    required: true
  },
  conversations: {
    type: Array,
    default: () => []
  }
});

const emit = defineEmits(["new-chat", "select-conversation", "archive-conversation"]);
</script>

<template>
  <aside class="sidebar">
    <div class="brand">
      <img
        class="brand-mark"
        alt=""
        src="https://api.dicebear.com/9.x/bottts-neutral/svg?seed=LangChain4j-Brand&backgroundColor=dff6ee&radius=12"
      >
      <div class="brand-text">
        <p class="brand-title">LangChain4j Chat</p>
        <p class="brand-subtitle">AI Services</p>
      </div>
    </div>

    <button class="new-chat" type="button" @click="emit('new-chat')">
      新会话
    </button>

    <div class="conversation-panel">
      <div class="conversation-panel-title">会话</div>
      <!-- 不展示 conversationId，只展示标题和最近消息摘要。 -->
      <div
        v-for="conversation in conversations"
        :key="conversation.conversationId"
        class="conversation-row"
        :class="{ active: conversation.conversationId === conversationId }"
      >
        <button
          class="conversation-item"
          type="button"
          @click="emit('select-conversation', conversation.conversationId)"
        >
          <span class="conversation-title">{{ conversation.title || "新会话" }}</span>
          <span class="conversation-preview">{{ conversation.lastMessagePreview || "还没有消息" }}</span>
        </button>
        <button
          class="conversation-delete"
          type="button"
          aria-label="删除会话"
          @click="emit('archive-conversation', conversation.conversationId)"
        >
          删除
        </button>
      </div>
      <div v-if="conversations.length === 0" class="conversation-empty">
        暂无会话
      </div>
    </div>

    <div class="sidebar-spacer"></div>
  </aside>
</template>
