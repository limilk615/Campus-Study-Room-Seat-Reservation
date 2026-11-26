<script setup>
import { computed, onBeforeUnmount, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { userStore, clearUser } from './store/user'
import { authApi } from './api'
import { startReminderLoop } from './utils/reminder'

const route = useRoute()
const router = useRouter()

const showNav = computed(() => route.path !== '/login')
const isAdmin = computed(() => userStore.user?.role === 'ADMIN')

// 座位图属于"选座"这一栏，其余页面直接用路径高亮
const activeMenu = computed(() => (route.path.startsWith('/rooms') ? '/rooms' : route.path))

// 预约提醒：登录状态下每分钟检查一次，到点弹通知
let stopReminder = null
onMounted(() => {
  stopReminder = startReminderLoop(() => !!userStore.user && userStore.user.role !== 'ADMIN')
})
onBeforeUnmount(() => stopReminder && stopReminder())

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
        <el-menu-item index="/credit">信用记录</el-menu-item>
        <el-menu-item index="/repairs">我的报修</el-menu-item>
        <el-menu-item v-if="isAdmin" index="/admin">管理后台</el-menu-item>
      </el-menu>
      <div class="user-box">
        <el-tag v-if="!isAdmin" type="success" effect="plain" round>信用分 {{ userStore.user?.credit }}</el-tag>
        <el-tag v-else type="warning" effect="plain" round>管理员</el-tag>
        <span class="name">{{ userStore.user?.name }}</span>
        <el-button link type="primary" @click="logout">退出</el-button>
      </div>
    </el-header>
    <el-main>
      <router-view />
    </el-main>
  </el-container>
</template>
