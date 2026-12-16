<script setup>
import { onMounted } from 'vue'
import NavBar from './components/NavBar.vue'
import ChatAssistant from './components/ChatAssistant.vue'
import ToastHost from './components/ToastHost.vue'
import { loadUser } from './session'
onMounted(loadUser)
</script>

<template>
  <NavBar />
  <main class="page">
    <router-view v-slot="{ Component, route }">
      <transition name="fade" mode="out-in">
        <component :is="Component" :key="route.path" />
      </transition>
    </router-view>
  </main>
  <ChatAssistant />
  <ToastHost />
</template>

<style scoped>
.page { width: 100%; max-width: 1080px; margin: 0 auto; padding: 26px 20px 64px; }
@media (max-width: 640px) { .page { padding: 18px 14px 56px; } }
</style>
