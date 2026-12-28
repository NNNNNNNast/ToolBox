<script setup>
import { GAMES, bestOf } from '../games'
</script>

<template>
  <div class="games-hall">
    <div class="hero">
      <h1>小游戏</h1>
      <p>五款即开即玩的小游戏。成绩提交后进入公共排行榜，看看谁能排第一。</p>
    </div>

    <div class="games-grid">
      <RouterLink v-for="game in GAMES" :key="game.code" :to="`/games/${game.code}`" class="game-card">
        <div class="game-card-mark">{{ game.icon }}</div>
        <div class="game-card-body">
          <div class="game-card-cat">{{ game.category }}</div>
          <h2 class="game-card-title">{{ game.name }}</h2>
          <p class="game-card-desc">{{ game.description }}</p>
          <div class="game-card-foot">
            <span>个人最好：{{ bestOf(game.code) }} {{ game.unit }}</span>
            <span class="game-card-go">进入 →</span>
          </div>
        </div>
      </RouterLink>
    </div>

    <section class="panel games-note">
      <h2 class="panel-title">说明</h2>
      <p class="hint">游戏完全在浏览器本地运行，不消耗服务器算力。提交成绩时会署名并写入公共排行榜，同一游戏每 5 秒最多提交一次。</p>
    </section>
  </div>
</template>
