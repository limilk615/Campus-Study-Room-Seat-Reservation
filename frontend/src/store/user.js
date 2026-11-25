import { reactive } from 'vue'
import { authApi } from '../api'

/** 全局只需要保存当前登录用户，不用上 Pinia */
export const userStore = reactive({
  user: null
})

export function setUser(user) {
  userStore.user = user
}

export function clearUser() {
  userStore.user = null
}

/** 刷新页面后用 Session 恢复登录态 */
export async function loadMe() {
  const user = await authApi.me()
  setUser(user)
  return user
}
