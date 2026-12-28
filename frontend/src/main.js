import { createApp } from 'vue'
import App from './App.vue'
import router from './router'
import { installGenshinEasterEgg } from './utils/easterEgg'
import './styles/main.css'

createApp(App).use(router).mount('#app')
installGenshinEasterEgg()
