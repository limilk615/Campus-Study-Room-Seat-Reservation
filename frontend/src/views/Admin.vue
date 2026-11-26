<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { adminApi } from '../api'

const tab = ref('reservations')

// ---------- 概览 ----------
const overview = ref(null)

// ---------- 预约 ----------
const reservations = ref([])
const rLoading = ref(false)
const filter = reactive({ date: '', status: '', keyword: '' })

// ---------- 座位 ----------
const rooms = ref([])
const roomId = ref(null)
const seats = ref([])
const sLoading = ref(false)

const tagDialog = ref(false)
const tagSeat = ref(null)
const tagList = ref([])
const ALL_TAGS = [
  { value: 'WINDOW', label: '靠窗' },
  { value: 'PLUG', label: '带插座' },
  { value: 'QUIET', label: '安静区' }
]

// ---------- 用户 ----------
const users = ref([])
const uLoading = ref(false)
const adjustDialog = ref(false)
const adjustForm = reactive({ userId: null, name: '', change: 0, reason: '' })
const logDrawer = ref(false)
const logList = ref([])
const logName = ref('')

// ---------- 报修 ----------
const repairs = ref([])
const pLoading = ref(false)

const statusType = {
  BOOKED: 'warning',
  CHECKED_IN: 'success',
  AWAY: 'primary',
  COMPLETED: 'info',
  CANCELLED: 'info',
  NO_SHOW: 'danger'
}
const statusOptions = [
  { value: 'BOOKED', label: '已预约' },
  { value: 'CHECKED_IN', label: '使用中' },
  { value: 'AWAY', label: '暂离中' },
  { value: 'COMPLETED', label: '已完成' },
  { value: 'CANCELLED', label: '已取消' },
  { value: 'NO_SHOW', label: '违约' }
]

async function loadOverview() {
  try {
    overview.value = await adminApi.overview()
  } catch (e) {
    // 统一提示
  }
}

async function loadReservations() {
  rLoading.value = true
  try {
    const params = {}
    if (filter.date) params.date = filter.date
    if (filter.status) params.status = filter.status
    if (filter.keyword) params.keyword = filter.keyword
    reservations.value = await adminApi.reservations(params)
  } catch (e) {
    // 统一提示
  } finally {
    rLoading.value = false
  }
}

function resetFilter() {
  filter.date = ''
  filter.status = ''
  filter.keyword = ''
  loadReservations()
}

async function forceCancel(row) {
  let reason
  try {
    const res = await ElMessageBox.prompt(
      `强制取消 ${row.date} ${row.start}-${row.end} ${row.seatCode}（${row.studentName}）。不扣信用分，请填写原因。`,
      '强制取消预约',
      { confirmButtonText: '确认取消', cancelButtonText: '返回', inputPlaceholder: '如：该座位临时维修' }
    )
    reason = res.value
  } catch (e) {
    return
  }
  try {
    await adminApi.cancelReservation(row.id, reason)
    ElMessage.success('已强制取消')
    await Promise.all([loadReservations(), loadOverview()])
  } catch (e) {
    // 统一提示
  }
}

async function loadRooms() {
  try {
    rooms.value = await adminApi.rooms()
  } catch (e) {
    // 统一提示
  }
}

async function toggleRoom(room) {
  try {
    await adminApi.setRoomEnabled(room.id, !room.enabled)
    ElMessage.success(`${room.name} 已${room.enabled ? '关闭' : '开放'}`)
    await loadRooms()
  } catch (e) {
    // 统一提示
  }
}

async function loadSeats() {
  sLoading.value = true
  try {
    seats.value = await adminApi.seats(roomId.value)
  } catch (e) {
    // 统一提示
  } finally {
    sLoading.value = false
  }
}

async function toggleSeatStatus(seat) {
  const toMaintenance = seat.status !== 'MAINTENANCE'
  const status = toMaintenance ? 'MAINTENANCE' : 'AVAILABLE'
  let note
  if (toMaintenance) {
    try {
      const res = await ElMessageBox.prompt('填写维修原因', '设为维修中', {
        confirmButtonText: '确定',
        cancelButtonText: '取消',
        inputPlaceholder: '如：桌面破损'
      })
      note = res.value
    } catch (e) {
      return
    }
  }
  try {
    await adminApi.setSeatStatus(seat.id, status, note)
    ElMessage.success(toMaintenance ? '已设为维修中' : '已恢复可用')
    await Promise.all([loadSeats(), loadOverview()])
  } catch (e) {
    // 统一提示
  }
}

function openTags(seat) {
  tagSeat.value = seat
  tagList.value = [...(seat.tags || [])]
  tagDialog.value = true
}

async function saveTags() {
  try {
    await adminApi.setSeatTags(tagSeat.value.id, tagList.value)
    tagDialog.value = false
    ElMessage.success('标签已保存')
    await loadSeats()
  } catch (e) {
    // 统一提示
  }
}

async function loadUsers() {
  uLoading.value = true
  try {
    users.value = await adminApi.users()
  } catch (e) {
    // 统一提示
  } finally {
    uLoading.value = false
  }
}

function openAdjust(user) {
  adjustForm.userId = user.id
  adjustForm.name = `${user.name}（${user.studentNo}，当前 ${user.credit} 分）`
  adjustForm.change = 0
  adjustForm.reason = ''
  adjustDialog.value = true
}

async function submitAdjust() {
  if (!adjustForm.change) {
    ElMessage.warning('分数变化不能为 0')
    return
  }
  try {
    await adminApi.adjustCredit(adjustForm.userId, adjustForm.change, adjustForm.reason)
    adjustDialog.value = false
    ElMessage.success('信用分已调整，流水已记录')
    await loadUsers()
  } catch (e) {
    // 统一提示
  }
}

async function openLogs(user) {
  try {
    logList.value = await adminApi.creditLogs(user.id)
    logName.value = `${user.name}（${user.studentNo}）`
    logDrawer.value = true
  } catch (e) {
    // 统一提示
  }
}

async function loadRepairs() {
  pLoading.value = true
  try {
    repairs.value = await adminApi.repairs()
  } catch (e) {
    // 统一提示
  } finally {
    pLoading.value = false
  }
}

async function handleRepair(row, status) {
  let note
  try {
    const res = await ElMessageBox.prompt(
      status === 'PROCESSING'
        ? `受理 ${row.seatCode} 的报修，座位将转为维修中。可填写处理说明。`
        : `标记 ${row.seatCode} 维修完成，座位恢复可用，上报人加 2 分。可填写处理说明。`,
      status === 'PROCESSING' ? '受理报修' : '完成维修',
      { confirmButtonText: '确定', cancelButtonText: '取消', inputPlaceholder: '选填' }
    )
    note = res.value
  } catch (e) {
    return
  }
  try {
    await adminApi.handleRepair(row.id, status, note)
    ElMessage.success('已更新工单')
    await Promise.all([loadRepairs(), loadOverview(), loadSeats(), loadUsers()])
  } catch (e) {
    // 统一提示
  }
}

const repairStatusType = { PENDING: 'warning', PROCESSING: 'primary', DONE: 'success' }

onMounted(async () => {
  await Promise.all([loadOverview(), loadReservations(), loadRooms(), loadUsers(), loadRepairs(), loadSeats()])
})

function onTabChange(name) {
  if (name === 'seats') loadSeats()
  if (name === 'users') loadUsers()
  if (name === 'repairs') loadRepairs()
}
</script>

<template>
  <div>
    <div class="page-head">
      <h2>管理后台</h2>
      <span class="sub">管理员视角：预约、座位、用户信用分、报修工单</span>
    </div>

    <el-card shadow="never" class="overview" v-if="overview">
      <div class="ov-item">
        <div class="ov-num">{{ overview.todayReservations }}</div>
        <div class="ov-label">今日预约</div>
      </div>
      <div class="ov-item">
        <div class="ov-num">{{ overview.activeReservations }}</div>
        <div class="ov-label">进行中</div>
      </div>
      <div class="ov-item danger">
        <div class="ov-num">{{ overview.noShowToday }}</div>
        <div class="ov-label">今日违约</div>
      </div>
      <div class="ov-item warn">
        <div class="ov-num">{{ overview.pendingRepairs }}</div>
        <div class="ov-label">待处理报修</div>
      </div>
      <div class="ov-item">
        <div class="ov-num">{{ overview.maintenanceSeats }}/{{ overview.totalSeats }}</div>
        <div class="ov-label">维修中座位</div>
      </div>
      <div class="ov-item">
        <div class="ov-num">{{ overview.studentCount }}</div>
        <div class="ov-label">学生账号</div>
      </div>
    </el-card>

    <el-tabs v-model="tab" class="admin-tabs" @tab-change="onTabChange">
      <!-- ========== 预约管理 ========== -->
      <el-tab-pane label="预约管理" name="reservations">
        <div class="toolbar">
          <el-date-picker
            v-model="filter.date"
            type="date"
            value-format="YYYY-MM-DD"
            placeholder="按日期筛选"
            clearable
            style="width: 160px"
          />
          <el-select v-model="filter.status" placeholder="全部状态" clearable style="width: 130px">
            <el-option v-for="o in statusOptions" :key="o.value" :label="o.label" :value="o.value" />
          </el-select>
          <el-input
            v-model="filter.keyword"
            placeholder="座位号 / 学号 / 姓名"
            clearable
            style="width: 200px"
            @keyup.enter="loadReservations"
          />
          <el-button type="primary" @click="loadReservations">查询</el-button>
          <el-button @click="resetFilter">重置</el-button>
          <span class="count">共 {{ reservations.length }} 条</span>
        </div>

        <el-table :data="reservations" v-loading="rLoading" stripe height="480" size="small">
          <el-table-column prop="seatCode" label="座位" width="80" />
          <el-table-column prop="roomName" label="阅览室" width="130" />
          <el-table-column label="预约人" width="130">
            <template #default="{ row }">
              {{ row.studentName }}<span class="muted"> {{ row.studentNo }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="date" label="日期" width="110" />
          <el-table-column label="时段" width="110">
            <template #default="{ row }">{{ row.start }}-{{ row.end }}</template>
          </el-table-column>
          <el-table-column label="人数" width="110">
            <template #default="{ row }">
              <el-tag v-if="row.partySize > 1" size="small" type="warning" effect="plain">
                {{ row.partySize }} 人组队
              </el-tag>
              <span v-else class="muted">单人</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag size="small" :type="statusType[row.status]">{{ row.statusText }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="credit" label="信用分" width="80" />
          <el-table-column prop="createdAt" label="创建时间" width="140" />
          <el-table-column label="操作" width="100" fixed="right">
            <template #default="{ row }">
              <el-button v-if="row.canCancel" link type="danger" @click="forceCancel(row)">强制取消</el-button>
              <span v-else class="muted">—</span>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- ========== 座位管理 ========== -->
      <el-tab-pane label="座位管理" name="seats">
        <div class="toolbar">
          <el-select v-model="roomId" placeholder="全部阅览室" clearable style="width: 180px" @change="loadSeats">
            <el-option v-for="r in rooms" :key="r.id" :label="r.name" :value="r.id" />
          </el-select>
          <div class="room-switches">
            <span v-for="r in rooms" :key="r.id" class="room-switch">
              <el-switch :model-value="r.enabled" @change="toggleRoom(r)" />
              <span class="room-name" :class="{ off: !r.enabled }">{{ r.name }}</span>
            </span>
          </div>
        </div>

        <el-table :data="seats" v-loading="sLoading" stripe height="480" size="small">
          <el-table-column prop="code" label="座位号" width="90" />
          <el-table-column prop="roomName" label="阅览室" width="150" />
          <el-table-column label="状态" width="110">
            <template #default="{ row }">
              <el-tag size="small" :type="row.status === 'MAINTENANCE' ? 'info' : 'success'">
                {{ row.status === 'MAINTENANCE' ? '维修中' : '可用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="标签" min-width="180">
            <template #default="{ row }">
              <el-tag v-for="t in row.tags" :key="t" size="small" effect="plain" class="tag-chip">
                {{ ALL_TAGS.find((x) => x.value === t)?.label || t }}
              </el-tag>
              <span v-if="!row.tags.length" class="muted">无</span>
            </template>
          </el-table-column>
          <el-table-column prop="note" label="备注" min-width="150" />
          <el-table-column label="操作" width="180" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openTags(row)">改标签</el-button>
              <el-button link :type="row.status === 'MAINTENANCE' ? 'success' : 'warning'" @click="toggleSeatStatus(row)">
                {{ row.status === 'MAINTENANCE' ? '恢复可用' : '设维修' }}
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- ========== 用户信用 ========== -->
      <el-tab-pane label="用户信用" name="users">
        <el-table :data="users" v-loading="uLoading" stripe height="480" size="small">
          <el-table-column prop="studentNo" label="学号" width="110" />
          <el-table-column prop="name" label="姓名" width="90" />
          <el-table-column prop="role" label="角色" width="90">
            <template #default="{ row }">
              <el-tag size="small" :type="row.role === 'ADMIN' ? 'warning' : ''">{{ row.role }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="credit" label="信用分" width="90" />
          <el-table-column prop="noShowCount" label="违约次数" width="100" />
          <el-table-column label="封禁" width="150">
            <template #default="{ row }">
              <span v-if="row.bannedUntil" class="danger-text">至 {{ row.bannedUntil }}</span>
              <span v-else class="muted">正常</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="200" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openAdjust(row)">调整分数</el-button>
              <el-button link @click="openLogs(row)">查看流水</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- ========== 报修工单 ========== -->
      <el-tab-pane label="报修工单" name="repairs">
        <el-table :data="repairs" v-loading="pLoading" stripe height="480" size="small">
          <el-table-column prop="seatCode" label="座位" width="80" />
          <el-table-column prop="roomName" label="阅览室" width="130" />
          <el-table-column label="上报人" width="130">
            <template #default="{ row }">
              {{ row.studentName }}<span class="muted"> {{ row.studentNo }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="content" label="问题描述" min-width="200" />
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag size="small" :type="repairStatusType[row.status]">{{ row.statusText }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="createdAt" label="提交时间" width="140" />
          <el-table-column label="处理" width="150">
            <template #default="{ row }">
              <span v-if="row.handledAt" class="muted">{{ row.handledBy }} {{ row.handleNote || '' }}</span>
              <span v-else class="muted">—</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="160" fixed="right">
            <template #default="{ row }">
              <el-button v-if="row.status === 'PENDING'" link type="primary" @click="handleRepair(row, 'PROCESSING')">
                受理
              </el-button>
              <el-button v-if="row.status === 'PROCESSING'" link type="success" @click="handleRepair(row, 'DONE')">
                完成维修
              </el-button>
              <span v-if="row.status === 'DONE'" class="muted">已结束</span>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>

    <!-- 标签编辑 -->
    <el-dialog v-model="tagDialog" :title="`修改标签 · ${tagSeat?.code || ''}`" width="380px">
      <el-checkbox-group v-model="tagList">
        <el-checkbox v-for="t in ALL_TAGS" :key="t.value" :label="t.value">{{ t.label }}</el-checkbox>
      </el-checkbox-group>
      <div class="dialog-tip">标签会直接影响学生端的筛选结果</div>
      <template #footer>
        <el-button @click="tagDialog = false">取消</el-button>
        <el-button type="primary" @click="saveTags">保存</el-button>
      </template>
    </el-dialog>

    <!-- 信用分调整 -->
    <el-dialog v-model="adjustDialog" title="调整信用分" width="420px">
      <el-descriptions :column="1" border style="margin-bottom: 14px">
        <el-descriptions-item label="用户">{{ adjustForm.name }}</el-descriptions-item>
      </el-descriptions>
      <el-form label-width="90px">
        <el-form-item label="分数变化">
          <el-input-number v-model="adjustForm.change" :min="-100" :max="100" :step="1" />
          <span class="muted" style="margin-left: 10px">正数加分，负数扣分</span>
        </el-form-item>
        <el-form-item label="原因">
          <el-input v-model="adjustForm.reason" placeholder="必须填写，会写入流水" maxlength="40" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="adjustDialog = false">取消</el-button>
        <el-button type="primary" @click="submitAdjust">确定调整</el-button>
      </template>
    </el-dialog>

    <!-- 流水抽屉 -->
    <el-drawer v-model="logDrawer" :title="`信用流水 · ${logName}`" size="520px">
      <el-empty v-if="logList.length === 0" description="暂无记录" />
      <el-timeline v-else>
        <el-timeline-item v-for="log in logList" :key="log.id" :timestamp="log.createdAt" :color="log.change > 0 ? '#2f9e5e' : '#e15c5c'">
          <div class="log-line">
            <span>{{ log.reason }}</span>
            <b :class="log.change > 0 ? 'plus' : 'minus'">{{ log.change > 0 ? '+' + log.change : log.change }}</b>
            <span class="muted">{{ log.beforeScore }} → {{ log.afterScore }}</span>
          </div>
        </el-timeline-item>
      </el-timeline>
    </el-drawer>
  </div>
</template>

<style scoped>
.page-head {
  display: flex;
  align-items: baseline;
  gap: 14px;
  margin-bottom: 16px;
}

.page-head h2 {
  margin: 0;
  font-size: 20px;
}

.sub {
  color: #8a91a3;
  font-size: 13px;
}

.overview {
  border-radius: 14px;
  margin-bottom: 12px;
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

.ov-item {
  flex: 1;
  min-width: 110px;
  text-align: center;
  padding: 6px 0;
  border-right: 1px solid #f0f2f6;
}

.ov-item:last-child {
  border-right: none;
}

.ov-num {
  font-size: 22px;
  font-weight: 600;
  color: #1f2430;
}

.ov-label {
  font-size: 12px;
  color: #8a91a3;
  margin-top: 4px;
}

.ov-item.danger .ov-num {
  color: #e15c5c;
}

.ov-item.warn .ov-num {
  color: #d98520;
}

.admin-tabs {
  padding: 4px 16px 16px;
  background: #fff;
  border-radius: 14px;
}

.toolbar {
  display: flex;
  gap: 10px;
  align-items: center;
  margin-bottom: 12px;
  flex-wrap: wrap;
}

.count {
  color: #8a91a3;
  font-size: 12px;
}

.room-switches {
  display: flex;
  gap: 16px;
  margin-left: auto;
  flex-wrap: wrap;
}

.room-switch {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
}

.room-name.off {
  color: #9aa0ad;
  text-decoration: line-through;
}

.muted {
  color: #9aa0ad;
  font-size: 12px;
}

.danger-text {
  color: #e15c5c;
  font-size: 12px;
}

.tag-chip {
  margin-right: 4px;
}

.dialog-tip {
  margin-top: 10px;
  font-size: 12px;
  color: #e6a23c;
}

.log-line {
  display: flex;
  gap: 10px;
  align-items: center;
}

.plus {
  color: #2f9e5e;
}

.minus {
  color: #e15c5c;
}
</style>
