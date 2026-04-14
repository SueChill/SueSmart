<script setup>
import { computed, nextTick, ref } from "vue";

defineProps({
  disabled: {
    type: Boolean,
    default: false
  }
});

const emit = defineEmits(["send"]);
const content = ref("");
const textarea = ref(null);
const canSend = computed(() => content.value.trim().length > 0);

function submit() {
  const text = content.value.trim();
  if (!text) {
    return;
  }
  content.value = "";
  emit("send", text);
  resizeTextarea();
}

function handleKeydown(event) {
  // Enter 直接发送，Shift + Enter 保留换行。
  if (event.key === "Enter" && !event.shiftKey) {
    event.preventDefault();
    submit();
  }
}

function resizeTextarea() {
  nextTick(() => {
    if (!textarea.value) {
      return;
    }
    textarea.value.style.height = "auto";
    textarea.value.style.height = `${Math.min(textarea.value.scrollHeight, 160)}px`;
  });
}
</script>

<template>
  <div class="composer-wrap">
    <form class="composer" :class="{ 'is-busy': disabled }" @submit.prevent="submit">
      <div class="composer-field">
        <textarea
          ref="textarea"
          v-model="content"
          :disabled="disabled"
          rows="1"
          placeholder="问点什么"
          @input="resizeTextarea"
          @keydown="handleKeydown"
        />
      </div>
      <button type="submit" :disabled="disabled || !canSend" aria-label="发送消息">
        {{ disabled ? "···" : "发送" }}
      </button>
    </form>
  </div>
</template>
