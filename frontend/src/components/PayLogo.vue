<script setup>
// Recognisable inline-SVG marks for each payment method. No image assets, no
// third-party logo CDN — everything is drawn inline so it renders offline and
// stays crisp at any size.
defineProps({
  name: { type: String, required: true }, // visa | mastercard | applepay | googlepay | alipay | wechat | card | wallet
  size: { type: Number, default: 26 }
})
</script>

<template>
  <span class="plogo" :style="{ height: size + 'px' }">
    <!-- Visa -->
    <svg v-if="name === 'visa'" viewBox="0 0 48 32" :height="size" role="img" aria-label="Visa">
      <rect width="48" height="32" rx="6" fill="#1a1f71" />
      <text x="24" y="21.5" text-anchor="middle" font-family="Arial, Helvetica, sans-serif"
            font-size="13.5" font-weight="800" font-style="italic" fill="#fff" letter-spacing=".4">VISA</text>
    </svg>

    <!-- Mastercard -->
    <svg v-else-if="name === 'mastercard'" viewBox="0 0 48 32" :height="size" role="img" aria-label="Mastercard">
      <rect width="48" height="32" rx="6" fill="#f4f2ee" />
      <circle cx="19" cy="16" r="8.4" fill="#eb001b" />
      <circle cx="29" cy="16" r="8.4" fill="#f79e1b" />
      <path d="M24 9.2a8.4 8.4 0 0 0 0 13.6 8.4 8.4 0 0 0 0-13.6z" fill="#ff5f00" />
    </svg>

    <!-- Apple Pay -->
    <svg v-else-if="name === 'applepay'" viewBox="0 0 48 32" :height="size" role="img" aria-label="Apple Pay">
      <rect width="48" height="32" rx="6" fill="#0b0b0b" />
      <g transform="translate(10 7) scale(0.03)" fill="#fff">
        <path d="M318.7 268.7c-.2-36.7 16.4-64.4 50-84.8-18.8-26.9-47.2-41.7-84.7-44.6-35.5-2.8-74.3 20.7-88.5 20.7-15 0-49.4-19.7-76.4-19.7C63.3 141.2 4 184.8 4 273.5q0 39.3 14.4 81.2c12.8 36.7 59 126.7 107.2 125.2 25.2-.6 43-17.9 75.8-17.9 31.8 0 48.3 17.9 76.4 17.9 48.6-.7 90.4-82.5 102.6-119.3-65.2-30.7-61.7-90-61.7-91.9zm-56.6-164.2c27.3-32.4 24.8-61.9 24-72.5-24.1 1.4-52 16.4-67.9 34.9-17.5 19.8-27.8 44.3-25.6 71.9 26.1 2 49.9-11.4 69.5-34.3z" />
      </g>
      <text x="28" y="21" text-anchor="middle" font-family="Arial, Helvetica, sans-serif"
            font-size="12.5" font-weight="700" fill="#fff">Pay</text>
    </svg>

    <!-- Google Pay -->
    <svg v-else-if="name === 'googlepay'" viewBox="0 0 48 32" :height="size" role="img" aria-label="Google Pay">
      <rect width="48" height="32" rx="6" fill="#fff" />
      <g transform="translate(5 5) scale(0.44)">
        <path fill="#4285F4" d="M45.12 24.5c0-1.56-.14-3.06-.4-4.5H24v8.51h11.84c-.51 2.75-2.06 5.08-4.39 6.64v5.52h7.11c4.16-3.83 6.56-9.47 6.56-16.17z" />
        <path fill="#34A853" d="M24 46c5.94 0 10.92-1.97 14.56-5.33l-7.11-5.52c-1.97 1.32-4.49 2.1-7.45 2.1-5.73 0-10.58-3.87-12.31-9.07H4.34v5.7C7.96 41.07 15.4 46 24 46z" />
        <path fill="#FBBC05" d="M11.69 28.18C11.25 26.86 11 25.45 11 24s.25-2.86.69-4.18v-5.7H4.34C2.85 17.09 2 20.45 2 24s.85 6.91 2.34 9.88l7.35-5.7z" />
        <path fill="#EA4335" d="M24 10.75c3.23 0 6.13 1.11 8.41 3.29l6.31-6.31C34.91 4.18 29.93 2 24 2 15.4 2 7.96 6.93 4.34 14.12l7.35 5.7c1.73-5.2 6.58-9.07 12.31-9.07z" />
      </g>
      <text x="30" y="21" text-anchor="middle" font-family="Arial, Helvetica, sans-serif"
            font-size="12.5" font-weight="700" fill="#5f6368">Pay</text>
    </svg>

    <!-- Alipay -->
    <svg v-else-if="name === 'alipay'" viewBox="0 0 48 32" :height="size" role="img" aria-label="Alipay">
      <rect width="48" height="32" rx="6" fill="#1677ff" />
      <text x="24" y="23" text-anchor="middle" font-size="19" font-weight="700" fill="#fff"
            font-family="'PingFang SC', 'Hiragino Sans GB', 'Microsoft YaHei', sans-serif">支</text>
    </svg>

    <!-- WeChat Pay -->
    <svg v-else-if="name === 'wechat'" viewBox="0 0 48 32" :height="size" role="img" aria-label="WeChat Pay">
      <rect width="48" height="32" rx="6" fill="#07c160" />
      <circle cx="20" cy="15" r="7.8" fill="#fff" />
      <circle cx="30" cy="17.5" r="6.2" fill="#fff" />
      <circle cx="17.6" cy="14.4" r="1.15" fill="#07c160" />
      <circle cx="22.4" cy="14.4" r="1.15" fill="#07c160" />
      <circle cx="28.2" cy="16.8" r="1" fill="#07c160" />
      <circle cx="31.8" cy="16.8" r="1" fill="#07c160" />
    </svg>

    <!-- Wallet -->
    <svg v-else-if="name === 'wallet'" viewBox="0 0 48 32" :height="size" role="img" aria-label="Wallet">
      <rect x="4" y="6" width="40" height="22" rx="4.5" fill="#2a1a1f" stroke="var(--gold-soft)" stroke-width="1.6" />
      <rect x="29" y="12.5" width="15" height="9" rx="3" fill="var(--gold)" />
      <circle cx="35.5" cy="17" r="1.7" fill="#2a1a1f" />
    </svg>

    <!-- Generic card -->
    <svg v-else viewBox="0 0 48 32" :height="size" role="img" aria-label="Card">
      <rect x="3" y="5" width="42" height="22" rx="4" fill="#2a1a1f" stroke="var(--gold-soft)" stroke-width="1.6" />
      <rect x="3" y="11" width="42" height="5" fill="var(--gold)" opacity=".8" />
      <rect x="8" y="20" width="12" height="3.4" rx="1.4" fill="var(--muted)" />
    </svg>
  </span>
</template>

<style scoped>
.plogo { display: inline-flex; align-items: center; }
.plogo svg { display: block; border-radius: 5px; box-shadow: var(--sh-1); }
</style>
