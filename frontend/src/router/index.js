import { createRouter, createWebHistory } from 'vue-router'
import HomeView from '../views/HomeView.vue'
import CategoryView from '../views/CategoryView.vue'
import ToolView from '../views/ToolView.vue'
import VoiceView from '../views/VoiceView.vue'
import GamesView from '../views/GamesView.vue'
import GameView from '../views/GameView.vue'
import ArcadeView from '../views/ArcadeView.vue'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', name: 'home', component: HomeView },
    { path: '/category/:code', name: 'category', component: CategoryView },
    { path: '/tool/:code', name: 'tool', component: ToolView },
    { path: '/voice', name: 'voice', component: VoiceView },
    { path: '/games', name: 'games', component: GamesView },
    { path: '/games/:code', name: 'game', component: GameView },
    { path: '/arcade', name: 'arcade', component: ArcadeView },
    { path: '/:pathMatch(.*)*', redirect: '/' }
  ],
  scrollBehavior: () => ({ top: 0 })
})

export default router
