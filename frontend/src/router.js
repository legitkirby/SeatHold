import { createRouter, createWebHistory } from 'vue-router'
import { getToken } from './session'
import LoginView from './views/LoginView.vue'
import EventsView from './views/EventsView.vue'
import EventDetailView from './views/EventDetailView.vue'
import SeatMapView from './views/SeatMapView.vue'
import CheckoutView from './views/CheckoutView.vue'
import OrdersView from './views/OrdersView.vue'
import DashboardView from './views/DashboardView.vue'
import AdminView from './views/AdminView.vue'
import WalletView from './views/WalletView.vue'
import FavoritesView from './views/FavoritesView.vue'
import NotificationsView from './views/NotificationsView.vue'
import WaitlistView from './views/WaitlistView.vue'
import AlertsView from './views/AlertsView.vue'
const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', component: LoginView },
    { path: '/', component: EventsView },
    { path: '/event/:id', component: EventDetailView },
    { path: '/events/:id', component: SeatMapView },
    { path: '/browse', component: EventsView },
    { path: '/dashboard', component: DashboardView },
    { path: '/wallet', component: WalletView },
    { path: '/checkout/:orderId', component: CheckoutView },
    { path: '/orders', component: OrdersView },
    { path: '/favorites', component: FavoritesView },
    { path: '/notifications', component: NotificationsView },
    { path: '/waitlist', component: WaitlistView },
    { path: '/alerts', component: AlertsView },
    { path: '/admin', component: AdminView, meta: { admin: true } }
  ]
})

// Browsing (list + event detail) is open to visitors; everything else needs a login.
const PUBLIC = path =>
  path === '/login' ||
  path === '/' ||
  path.startsWith('/browse') ||
  path.startsWith('/event/')

// Exported so the session layer only redirects away from pages that need a login.
export const needsAuth = path => !PUBLIC(path)

router.beforeEach(to => {
  const loggedIn = !!getToken()
  if (!loggedIn && needsAuth(to.path)) {
    // Remember where the user was headed so we can send them back after sign-in.
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  // Keep the sign-in route reachable so users can replace a stale saved token.
})

export default router
