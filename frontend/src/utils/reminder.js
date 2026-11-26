import { ElNotification } from 'element-plus'
import { reservationApi } from '../api'

/**
 * 预约提醒：前端定时拉一次"我的预约"，在关键时间点弹通知。
 * 之所以放前端而不是后端推，是因为课设没有消息中间件/WebSocket，
 * 用轮询把体验做到位，讲的时候也说得清"为什么是轮询"。
 *
 * 三个提醒：
 *   - 开始前 30 分钟、5 分钟：该去签到了
 *   - 使用中离结束 10 分钟：要不要续约 / 收拾离开
 *   - 暂离剩 5 分钟：再不回来座位会被释放
 */

const POLL_MS = 60 * 1000

/** 同一条提醒只弹一次，避免每分钟都弹 */
function once(key) {
  if (localStorage.getItem(key)) return false
  localStorage.setItem(key, '1')
  return true
}

function tsOf(date, time) {
  return new Date(`${date}T${time}:00`).getTime()
}

function notify(title, message, type = 'warning') {
  ElNotification({
    title,
    message,
    type,
    duration: 8000,
    position: 'bottom-right'
  })
}

async function check(list) {
  const now = Date.now()

  for (const item of list) {
    const startTs = tsOf(item.date, item.start)
    const endTs = tsOf(item.date, item.end)

    if (item.status === 'BOOKED') {
      const toStart = (startTs - now) / 60000
      if (toStart > 5 && toStart <= 30 && once(`seat-remind:start30:${item.id}`)) {
        notify('预约即将开始', `${item.seatCode}（${item.roomName}）将在 ${item.start} 开始，还有 ${Math.round(toStart)} 分钟，记得签到。`)
      }
      if (toStart > 0 && toStart <= 5 && once(`seat-remind:start5:${item.id}`)) {
        notify('马上开始', `${item.seatCode} 还有 ${Math.round(toStart)} 分钟开始，逾期 15 分钟未签到会记违约并扣 10 分。`, 'error')
      }
    }

    if (item.status === 'CHECKED_IN') {
      const toEnd = (endTs - now) / 60000
      if (toEnd > 0 && toEnd <= 10 && once(`seat-remind:end10:${item.id}`)) {
        notify('使用时间快到了', `${item.seatCode} 的预约 ${item.end} 结束，还剩 ${Math.round(toEnd)} 分钟。`, 'info')
      }
    }

    if (item.status === 'AWAY' && item.awayLeftMinutes != null) {
      if (item.awayLeftMinutes <= 5 && once(`seat-remind:away:${item.id}:${item.awayUntil}`)) {
        notify('暂离即将超时', `${item.seatCode} 还有 ${item.awayLeftMinutes} 分钟未归，超时座位将自动释放。`, 'error')
      }
    }
  }
}

export function startReminderLoop(isLoggedIn) {
  let stopped = false

  const run = async () => {
    if (stopped || !isLoggedIn()) return
    try {
      const list = await reservationApi.mine()
      if (Array.isArray(list)) await check(list)
    } catch (e) {
      // 401 会由拦截器跳登录页，这里静默
    }
  }

  run()
  const timer = setInterval(run, POLL_MS)

  return () => {
    stopped = true
    clearInterval(timer)
  }
}
