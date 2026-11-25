<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { userStore, clearUser } from './store/user'
import { authApi } from './api'

const route = useRoute()
const router = useRouter()

const showNav = computed(() => route.path !== '/login')
const activeMenu = computed(() => (route.path.startsWith('/rooms') ? '/rooms' : '/mine'))

async function logout() {
  try {
    await authApi.logout()
  } catch (e) {
    // 后端已失效也无所谓，本地状态清掉就行
  }
  clearUser()
  router.push('/login')
}
</script>

<template>
  <el-container class="app-shell">
    <el-header v-if="showNav" class="app-header">
      <div class="brand">图书馆座位预约</div>
      <el-menu
        mode="horizontal"
        :default-active="activeMenu"
        :ellipsis="false"
        router
        class="nav"
      >
        <el-menu-item index="/rooms">选座</el-menu-item>
        <el-menu-item index="/mine">我的预约</el-menu-item>
      </el-menu>
      <div class="user-box">
        <el-tag type="success" effect="plain" round>信用分 {{ userStore.user?.credit }}</el-tag>
        <span class="name">{{ userStore.user?.name }}</span>
        <el-button link type="primary" @click="logout">退出</el-button>
      </div>
    </el-header>
    <el-main>
      <router-view />
    </el-main>
  </el-container>
</template>
