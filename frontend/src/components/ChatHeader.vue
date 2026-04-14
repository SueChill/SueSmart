<script setup>
defineProps({
  status: {
    type: String,
    required: true
  }
});
</script>

<template>
  <header class="topbar">
    <h1>聊天</h1>
    <div class="status">{{ status }}</div>
  </header>
</template>
