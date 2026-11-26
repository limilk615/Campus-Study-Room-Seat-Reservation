import { createRouter, createWebHashHistory } from 'vue-router'
import { userStore, loadMe } from '../store/user'
import Login from '../views/Login.vue'
import AdminLogin from '../views/AdminLogin.vue'
import Rooms from '../views/Rooms.vue'
import SeatMap from '../views/SeatMap.vue'
import Mine from '../views/Mine.vue'
import Credit from '../views/Credit.vue'
import Repairs from '../views/Repairs.vue'
import Admin from '../views/Admin.vue'

const router = createRouter({
  // 用 hash 模式，部署时不用配后端路由转发
  history: createWebHashHistory(),
  routes: [
    { path: '/', redirect: '/rooms' },
    { path: '/login', component: Login, meta: { title: '登录' } },
    // 管理端独立登录入口，学生账号在这里会被拒绝
    { path: '/admin/login', component: AdminLogin, meta: { title: '管理员登录' } },
    { path: '/rooms', component: Rooms, meta: { title: '选择阅览室' } },
    { path: '/rooms/:id/seats', component: SeatMap, meta: { title: '座位图' } },
    { path: '/mine', component: Mine, meta: { title: '我的预约' } },
    { path: '/credit', component: Credit, meta: { title: '信用记录' } },
    { path: '/repairs', component: Repairs, meta: { title: '我的报修' } },
    { path: '/admin', component: Admin, meta: { title: '管理后台', adminOnly: true } }
  ]
})

// 没登录就先去登录页；已登录但内存里没用户（刷新页面）就用 Session 恢复一次
router.beforeEach(async (to) => {
  if (to.path === '/login' || to.path === '/admin/login') {
    return true
  }
  if (!userStore.user) {
    try {
      await loadMe()
    } catch (e) {
      return '/login'
    }
  }
  // 管理端页面只给 ADMIN，学生手输地址也进不去
  if (to.meta.adminOnly && userStore.user.role !== 'ADMIN') {
    return '/rooms'
  }
  return true
})

export default router
