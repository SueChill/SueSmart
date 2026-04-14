<script setup>
const props = defineProps({
  message: {
    type: Object,
    required: true
  }
});

function roleText(role) {
  return role === "system" ? "系统" : role;
}

function avatarSrc(role) {
  const avatars = {
    assistant: "https://api.dicebear.com/9.x/bottts-neutral/svg?seed=LangChain4j&backgroundColor=dff6ee&radius=12",
    user: "https://api.dicebear.com/9.x/personas/svg?seed=HappyUser&backgroundColor=e9f5f1&radius=12",
    system: "https://api.dicebear.com/9.x/identicon/svg?seed=System&backgroundColor=eef0f3&radius=12"
  };
  return avatars[role] || avatars.system;
}
</script>

<template>
  <article class="message" :class="props.message.role">
    <img
      class="avatar"
      alt=""
      :src="avatarSrc(props.message.role)"
    >
    <div class="message-body">
      <div v-if="props.message.role === 'system'" class="role">{{ roleText(props.message.role) }}</div>
      <div class="bubble">
        <div v-if="props.message.pending" class="typing-indicator" aria-label="正在生成">
          <span></span>
          <span></span>
          <span></span>
        </div>
        <template v-else>{{ props.message.content }}</template>
      </div>
    </div>
  </article>
</template>
