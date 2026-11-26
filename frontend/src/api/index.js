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
  // 学生自助注册，成功后直接是登录态
  register: (data) => request.post('/auth/register', data),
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
  back: (id) => request.post(`/reservations/${id}/back`),
  // 研讨室组队：接受 / 拒绝同行邀请
  accept: (id) => request.post(`/reservations/${id}/accept`),
  reject: (id) => request.post(`/reservations/${id}/reject`)
}

export const creditApi = {
  mine: () => request.get('/credit/mine')
}

export const repairApi = {
  create: (data) => request.post('/repairs', data),
  mine: () => request.get('/repairs/mine')
}

export const adminApi = {
  overview: () => request.get('/admin/overview'),
  reservations: (params) => request.get('/admin/reservations', { params }),
  cancelReservation: (id, reason) => request.post(`/admin/reservations/${id}/cancel`, { reason }),
  users: () => request.get('/admin/users'),
  adjustCredit: (id, change, reason) => request.post(`/admin/users/${id}/credit`, { change, reason }),
  creditLogs: (id) => request.get(`/admin/users/${id}/credit-logs`),
  seats: (roomId) => request.get('/admin/seats', { params: roomId ? { roomId } : {} }),
  setSeatStatus: (id, status, note) => request.post(`/admin/seats/${id}/status`, { status, note }),
  setSeatTags: (id, tags) => request.post(`/admin/seats/${id}/tags`, { tags }),
  rooms: () => request.get('/admin/rooms'),
  setRoomEnabled: (id, enabled) => request.post(`/admin/rooms/${id}/enabled`, { enabled }),
  repairs: () => request.get('/admin/repairs'),
  handleRepair: (id, status, note) => request.post(`/admin/repairs/${id}/handle`, { status, note })
}

export default request
