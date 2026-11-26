<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import QRCode from 'qrcode'
import { reservationApi } from '../api'
import { userStore } from '../store/user'

const list = ref([])
const loading = ref(false)

// 扫码签到弹窗
const qrVisible = ref(false)
const qrImage = ref('')
const qrCode = ref('')
const qrItem = ref(null)
const scanning = ref(false)

const tagType = {
  INVITED: 'warning',
  BOOKED: 'warning',
  AWAY: 'primary',
  CHECKED_IN: 'success',
  COMPLETED: 'info',
  CANCELLED: 'info',
  NO_SHOW: 'danger'
}

// 组队预约里"已确认"的人数（含发起人）
function confirmedCount(item) {
  if (!item.members) return 1
  const ok = item.members.filter((m) => ['BOOKED', 'CHECKED_IN', 'AWAY'].includes(m.status)).length
  return ok + 1
}

const activeCount = computed(() =>
  list.value.filter((r) => ['BOOKED', 'CHECKED_IN', 'AWAY'].includes(r.status)).length
)

async function load() {
  loading.value = true
  try {
    list.value = await reservationApi.mine()
  } catch (e) {
    // 提示统一弹出
  } finally {
    loading.value = false
  }
}

async function checkin(item) {
  try {
    await reservationApi.checkin(item.id)
    ElMessage.success('签到成功，座位已锁定')
    await load()
  } catch (e) {
    await load()
  }
}

/** 生成签到二维码：后端只给一个签到码，图形由前端画 */
async function openQr(item) {
  try {
    const code = await reservationApi.checkinCode(item.id)
    qrCode.value = code
    qrItem.value = item
    qrImage.value = await QRCode.toDataURL(code, { width: 220, margin: 1 })
    qrVisible.value = true
  } catch (e) {
    await load()
  }
}

/** 模拟"扫码"：扫码枪/手机读到的就是这个签到码，这里直接回传给后端 */
async function simulateScan() {
  scanning.value = true
  try {
    await reservationApi.checkinByCode(qrCode.value)
    qrVisible.value = false
    ElMessage.success('扫码签到成功')
    await load()
  } catch (e) {
    await load()
  } finally {
    scanning.value = false
  }
}

async function goAway(item) {
  try {
    await ElMessageBox.confirm(
      `座位会为你保留 30 分钟，超时未回将自动释放（${item.seatCode}）。`,
      '暂离',
      { confirmButtonText: '确定暂离', cancelButtonText: '取消', type: 'warning' }
    )
  } catch (e) {
    return
  }
  try {
    await reservationApi.away(item.id)
    ElMessage.success('已进入暂离，座位保留 30 分钟')
    await load()
  } catch (e) {
    await load()
  }
}

async function comeBack(item) {
  try {
    await reservationApi.back(item.id)
    ElMessage.success('欢迎回来，座位继续使用')
    await load()
  } catch (e) {
    await load()
  }
}

async function cancel(item) {
  try {
    await ElMessageBox.confirm(
      `确定取消 ${item.date} ${item.start}-${item.end} 的 ${item.seatCode} 吗？距离开始不足 30 分钟取消会扣 5 分。`,
      '取消预约',
      { confirmButtonText: '确定取消', cancelButtonText: '再想想', type: 'warning' }
    )
  } catch (e) {
    return
  }
  try {
    await reservationApi.cancel(item.id)
    ElMessage.success('已取消')
    await load()
  } catch (e) {
    await load()
  }
}

// ---------- 研讨室组队邀请 ----------
async function acceptInvite(item) {
  try {
    await reservationApi.accept(item.id)
    ElMessage.success('已接受邀请，座位已为你保留')
    await load()
  } catch (e) {
    await load()
  }
}

async function rejectInvite(item) {
  try {
    await ElMessageBox.confirm(
      `拒绝后这个名额会让出来，不扣信用分；发起人可能因人数不足解散组队。`,
      '拒绝邀请',
      { confirmButtonText: '确定拒绝', cancelButtonText: '再看看', type: 'warning' }
    )
  } catch (e) {
    return
  }
  try {
    await reservationApi.reject(item.id)
    ElMessage.success('已拒绝邀请')
    await load()
  } catch (e) {
    await load()
  }
}

onMounted(load)

// 倒计时：每 30 秒刷新一次，页面上能直接看到"还有多久开始 / 还剩多久"
const nowTs = ref(Date.now())
const tick = setInterval(() => {
  nowTs.value = Date.now()
}, 30000)
onBeforeUnmount(() => clearInterval(tick))

function remainText(item) {
  if (!item.date || !item.start || !item.end) return ''
  const startTs = new Date(`${item.date}T${item.start}:00`).getTime()
  const endTs = new Date(`${item.date}T${item.end}:00`).getTime()
  const now = nowTs.value
  const mins = (ms) => Math.max(0, Math.round(Math.abs(ms) / 60000))

  if (item.status === 'BOOKED') {
    return startTs > now ? `距开始 ${mins(startTs - now)} 分钟` : `已开始 ${mins(startTs - now)} 分钟`
  }
  if (item.status === 'INVITED') {
    return startTs > now ? `距开始 ${mins(startTs - now)} 分钟，请在开始前确认邀请` : '邀请已失效'
  }
  if (item.status === 'CHECKED_IN') {
    return endTs > now ? `还剩 ${mins(endTs - now)} 分钟` : '已到结束时间'
  }
  return ''
}
</script>

<template>
  <div>
    <div class="page-head">
      <h2>我的预约</h2>
      <div class="summary">
        <el-tag effect="plain" round>进行中 {{ activeCount }}</el-tag>
        <el-tag type="success" effect="plain" round>信用分 {{ userStore.user?.credit }}</el-tag>
      </div>
    </div>

    <el-card shadow="never" v-loading="loading" class="panel">
      <el-empty v-if="!loading && list.length === 0" description="还没有预约记录，去选个座位吧">
        <el-button type="primary" @click="$router.push('/rooms')">去选座</el-button>
      </el-empty>

      <div v-for="item in list" :key="item.id" class="item">
        <div class="seat-code">{{ item.seatCode }}</div>

        <div class="info">
          <div class="line1">
            <span class="room">{{ item.roomName }}</span>
            <el-tag :type="tagType[item.status]" size="small" effect="light">{{ item.statusText }}</el-tag>
            <el-tag v-if="item.masterId" size="small" effect="plain" type="info">组队成员</el-tag>
            <el-tag v-else-if="item.seminar && item.partySize > 1" size="small" effect="plain" type="warning">
              组队 {{ item.partySize }} 人
            </el-tag>
          </div>
          <div class="line2">{{ item.date }} · {{ item.start }} - {{ item.end }}</div>
          <div class="line3 countdown" v-if="remainText(item)">{{ remainText(item) }}</div>
          <div class="line3 invite" v-if="item.masterId && item.ownerName">
            {{ item.ownerName }} 邀请你参加本次研讨室讨论
          </div>
          <div class="line3 party" v-if="!item.masterId && item.members && item.members.length">
            已确认 {{ confirmedCount(item) }} / {{ item.partySize }} 人（需 4 人以上）
            <span class="member-chips">
              <span
                v-for="m in item.members"
                :key="m.reservationId"
                class="chip"
                :class="{
                  ok: ['BOOKED', 'CHECKED_IN', 'AWAY'].includes(m.status),
                  no: m.status === 'CANCELLED'
                }"
              >{{ m.studentName }} · {{ m.statusText }}</span>
            </span>
          </div>
          <div class="line3" v-if="item.checkinAt">签到时间 {{ item.checkinAt }}</div>
          <div class="line3 away" v-if="item.status === 'AWAY'">
            暂离中，剩余 {{ item.awayLeftMinutes ?? 0 }} 分钟（截止 {{ item.awayUntil }}）
          </div>
        </div>

        <div class="actions">
          <el-button
            v-if="item.canAccept"
            type="primary"
            size="small"
            @click="acceptInvite(item)"
          >接受邀请</el-button>
          <el-button
            v-if="item.canReject"
            size="small"
            @click="rejectInvite(item)"
          >拒绝</el-button>
          <el-button
            v-if="item.canCheckin"
            type="primary"
            size="small"
            @click="checkin(item)"
          >签到</el-button>
          <el-button
            v-if="item.status === 'BOOKED'"
            type="success"
            size="small"
            @click="openQr(item)"
          >签到码</el-button>
          <el-button
            v-if="item.canAway"
            size="small"
            @click="goAway(item)"
          >暂离</el-button>
          <el-button
            v-if="item.canBack"
            type="primary"
            size="small"
            @click="comeBack(item)"
          >回到座位</el-button>
          <el-button
            v-if="item.canCancel"
            size="small"
            @click="cancel(item)"
          >取消</el-button>
        </div>
      </div>
    </el-card>

    <el-dialog v-model="qrVisible" title="签到二维码" width="360px" align-center>
      <div class="qr-wrap">
        <img v-if="qrImage" :src="qrImage" alt="签到二维码" class="qr-img" />
        <div class="qr-code">{{ qrCode }}</div>
        <div class="qr-tip">
          到馆后在座位旁的签到二维码处扫码；演示环境点击下方按钮模拟"扫一下"
        </div>
        <el-button type="primary" :loading="scanning" @click="simulateScan" style="width: 100%">
          模拟扫码签到
        </el-button>
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
.page-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 20px;
}

.page-head h2 {
  margin: 0;
  font-size: 20px;
}

.summary {
  display: flex;
  gap: 10px;
}

.panel {
  border-radius: 14px;
}

.item {
  display: flex;
  align-items: center;
  gap: 18px;
  padding: 16px 4px;
  border-bottom: 1px solid #f0f2f6;
}

.item:last-child {
  border-bottom: none;
}

.seat-code {
  width: 76px;
  height: 52px;
  border-radius: 10px;
  background: #eef4ff;
  color: #2c6bed;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  flex: none;
}

.info {
  flex: 1;
}

.line1 {
  display: flex;
  align-items: center;
  gap: 10px;
}

.room {
  font-weight: 600;
}

.line2 {
  color: #5b6478;
  font-size: 13px;
  margin-top: 6px;
}

.line3 {
  color: #9aa0ad;
  font-size: 12px;
  margin-top: 4px;
}

.line3.away {
  color: #d98520;
}

.line3.countdown {
  color: #2c6bed;
}

.line3.invite {
  color: #d98520;
}

.line3.party {
  color: #5b6478;
}

.member-chips {
  display: inline-flex;
  gap: 6px;
  margin-left: 8px;
  flex-wrap: wrap;
  vertical-align: middle;
}

.chip {
  padding: 1px 8px;
  border-radius: 10px;
  font-size: 11px;
  background: #f3f4f8;
  color: #8a91a3;
  border: 1px solid #e5e7ef;
}

.chip.ok {
  background: #eaf6ef;
  color: #2f9e5e;
  border-color: #bfe3cd;
}

.chip.no {
  background: #fdeeee;
  color: #d0453e;
  border-color: #f3c9c6;
  text-decoration: line-through;
}

.actions {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
  justify-content: flex-end;
}

.qr-wrap {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
}

.qr-img {
  width: 220px;
  height: 220px;
  border: 1px solid #e8eaf0;
  border-radius: 10px;
}

.qr-code {
  font-family: Consolas, monospace;
  font-size: 13px;
  color: #5b6478;
  letter-spacing: 1px;
}

.qr-tip {
  font-size: 12px;
  color: #9aa0ad;
  text-align: center;
  line-height: 1.6;
}
</style>
