import axios from 'axios'
import { ElMessage } from 'element-plus'

/**
 * 统一请求封装。
 * 后端固定返回 { code, message, data }：
 *   code === 0  → 直接把 data 交给页面
 *   其它        → 弹出 message，并让调用方的 catch 收到错误
 */
const request = axios.create({
  baseURL: '/api',
  timeout: 10000,
  // 带上 Cookie，Session 登录态靠它
  withCredentials: true
})

request.interceptors.response.use(
  (response) => {
    const body = response.data
    if (body && body.code === 0) {
      return body.data
    }
    if (body && body.code === 401) {
      if (!location.hash.startsWith('#/login')) {
        location.hash = '#/login'
        ElMessage.error('登录已失效，请重新登录')
      }
      return Promise.reject(new Error('未登录'))
    }
    ElMessage.error((body && body.message) || '请求失败')
    return Promise.reject(new Error((body && body.message) || '请求失败'))
  },
  (error) => {
    ElMessage.error('网络异常，请检查后端服务是否已启动')
    return Promise.reject(error)
  }
)

export const authApi = {
  login: (data) => request.post('/auth/login', data),
  me: () => request.get('/auth/me'),
  logout: () => request.post('/auth/logout')
}

export const roomApi = {
  list: () => request.get('/rooms'),
  seats: (roomId, params) => request.get(`/rooms/${roomId}/seats`, { params })
}

export const reservationApi = {
  create: (data) => request.post('/reservations', data),
  mine: () => request.get('/reservations/mine'),
  cancel: (id) => request.post(`/reservations/${id}/cancel`),
  checkin: (id) => request.post(`/reservations/${id}/checkin`),
  // 签到码（二维码内容），扫码后回到 checkinByCode
  checkinCode: (id) => request.get(`/reservations/${id}/checkin-code`),
  checkinByCode: (code) => request.post('/reservations/checkin-by-code', { code }),
  // 暂离 / 返回座位
  away: (id) => request.post(`/reservations/${id}/away`),
  back: (id) => request.post(`/reservations/${id}/back`)
}

export default request
