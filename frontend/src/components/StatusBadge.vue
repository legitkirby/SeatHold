<script setup>
import { ORDER_STATUS, statusClass } from '../lib/orders'
defineProps({ status: { type: String, required: true } })
</script>

<template>
  <span class="badge" :class="statusClass(status)">{{ ORDER_STATUS[status] || status }}</span>
</template>
