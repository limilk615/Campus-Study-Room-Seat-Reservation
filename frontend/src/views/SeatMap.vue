<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { roomApi, reservationApi, repairApi } from '../api'

const route = useRoute()
const router = useRouter()
const roomId = route.params.id

const room = ref(null)
const map = ref(null)
const loading = ref(false)
const ready = ref(false)

const date = ref('')
const start = ref('')
const end = ref('')

const selected = ref(null)
const dialog = ref(false)
const submitting = ref(false)

// ---------- 研讨室组队 ----------
const isSeminar = computed(() => room.value?.type === 'SEMINAR')
const memberText = ref('')
const memberNos = computed(() =>
  memberText.value
    .split(/[\s,，、;；]+/)
    .map((s) => s.trim())
    .filter(Boolean)
    .filter((v, i, arr) => arr.indexOf(v) === i)
)
const partyTotal = computed(() => memberNos.value.length + 1)

// ---------- 时间工具 ----------
function pad(n) {
  return String(n).padStart(2, '0')
}

function todayStr() {
  const d = new Date()
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
}

function toMin(t) {
  if (!t) return 0
  const [h, m] = t.split(':').map(Number)
  return h * 60 + m
}

function toHM(min) {
  return `${pad(Math.floor(min / 60))}:${pad(min % 60)}`
}

// ---------- 可选时间 ----------
const slots = computed(() => {
  if (!room.value) return []
  const out = []
  const open = toMin(room.value.openTime)
  const close = toMin(room.value.closeTime)
  const step = room.value.slotMinutes
  for (let m = open; m <= close; m += step) {
    out.push(toHM(m))
  }
  return out
})

const startOptions = computed(() => slots.value.slice(0, -1))

const endOptions = computed(() =>
  slots.value.filter((t) => toMin(t) > toMin(start.value))
)

const priceText = computed(() =>
  start.value && end.value ? `${end.value}（共 ${(toMin(end.value) - toMin(start.value)) / 60} 小时）` : ''
)

// ---------- 数据加载 ----------
async function load() {
  if (!date.value || !start.value || !end.value) return
  loading.value = true
  try {
    map.value = await roomApi.seats(roomId, {
      date: date.value,
      start: start.value,
      end: end.value
    })
  } catch (e) {
    // 提示统一弹出
  } finally {
    loading.value = false
  }
}

function disabledDate(time) {
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  const max = new Date(today)
  max.setDate(max.getDate() + 3)
  return time < today || time > max
}

function onStartChange() {
  if (!end.value || toMin(end.value) <= toMin(start.value)) {
    const close = toMin(room.value.closeTime)
    end.value = toHM(Math.min(close, toMin(start.value) + 60))
  }
}

// ---------- 座位筛选 ----------
// 三个标签可以多选，同时选中时按"全都满足"过滤，例如 靠窗+插座
const TAG_LABELS = {
  WINDOW: '靠窗',
  PLUG: '带插座',
  QUIET: '安静区'
}
const filters = ref([])

function matchTags(seat) {
  if (!filters.value.length) return true
  const tags = seat.tags || []
  return filters.value.every((t) => tags.includes(t))
}

const matchCount = computed(() => {
  if (!map.value) return 0
  return map.value.seats.filter((s) => matchTags(s)).length
})

function seatClass(seat) {
  return {
    dim: filters.value.length > 0 && !matchTags(seat),
    hit: filters.value.length > 0 && matchTags(seat)
  }
}

// ---------- 选座 ----------
const statusText = {
  FREE: '空闲',
  OCCUPIED: '已被预约',
  MINE: '我的预约',
  MAINTENANCE: '维修中'
}

function clickSeat(seat) {
  if (seat.status === 'OCCUPIED') {
    ElMessage.warning(isSeminar.value
      ? '该研讨室在这个时段已被整间预约，换个时段或换一间吧'
      : `${seat.code} 在该时段已被他人预约`)
    return
  }
  if (seat.status === 'MAINTENANCE') {
    ElMessage.warning(`${seat.code} 正在维修，暂不可预约`)
    return
  }
  if (seat.status === 'MINE') {
    ElMessage.info(`${seat.code} 是你自己预约的座位`)
    return
  }
  selected.value = seat
  memberText.value = ''
  dialog.value = true
}

async function confirmBook() {
  if (isSeminar.value && partyTotal.value < 4) {
    ElMessage.warning('研讨室需 4 人以上使用，请先添加同行同学的学号')
    return
  }
  submitting.value = true
  try {
    await reservationApi.create({
      seatId: selected.value.id,
      date: date.value,
      startTime: start.value,
      endTime: end.value,
      members: isSeminar.value ? memberNos.value : []
    })
    ElMessage.success(isSeminar.value
      ? `组队预约已提交：共 ${partyTotal.value} 人，等待同学确认邀请`
      : `预约成功：${selected.value.code}`)
    dialog.value = false
    selected.value = null
    await load()
  } catch (e) {
    // 冲突、超时长等提示已统一弹出
  } finally {
    submitting.value = false
  }
}

// ---------- 报修 ----------
const repairVisible = ref(false)
const repairSeatId = ref(null)
const repairText = ref('')
const repairing = ref(false)

function openRepair() {
  repairSeatId.value = null
  repairText.value = ''
  repairVisible.value = true
}

async function submitRepair() {
  if (!repairSeatId.value) {
    ElMessage.warning('请选择要报修的座位')
    return
  }
  repairing.value = true
  try {
    await repairApi.create({ seatId: repairSeatId.value, content: repairText.value })
    repairVisible.value = false
    ElMessage.success('报修已提交，管理员受理后该座位会转为维修中')
  } catch (e) {
    // 统一提示
  } finally {
    repairing.value = false
  }
}

// ---------- 初始化 ----------
onMounted(async () => {
  try {
    const rooms = await roomApi.list()
    room.value = rooms.find((r) => String(r.id) === String(roomId))
  } catch (e) {
    return
  }
  if (!room.value) {
    ElMessage.error('阅览室不存在')
    router.push('/rooms')
    return
  }

  const open = toMin(room.value.openTime)
  const close = toMin(room.value.closeTime)
  const step = room.value.slotMinutes

  // 默认：今天下一个可约的整点时段；今天约不上就跳明天
  let d = new Date()
  let nowMin = d.getHours() * 60 + d.getMinutes()
  let s = Math.max(open, Math.ceil((nowMin + 5) / step) * step)
  if (s + step > close) {
    d = new Date(Date.now() + 24 * 60 * 60 * 1000)
    s = open
  }
  date.value = `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
  start.value = toHM(s)
  end.value = toHM(Math.min(close, s + 60))

  ready.value = true
  await load()
})

watch([date, start, end], () => {
  if (ready.value) {
    selected.value = null
    load()
  }
})
</script>

<template>
  <div v-if="room">
    <el-page-header content="座位图" @back="router.push('/rooms')" class="back" />

    <el-card shadow="never" class="panel">
      <div class="panel-head">
        <div>
          <div class="room-name">{{ room.name }}</div>
          <div class="room-sub">
            {{ room.building }} {{ room.floor }} 楼 · {{ room.openTime }}-{{ room.closeTime }}
          </div>
        </div>
        <div class="head-right">
          <el-tag v-if="isSeminar" type="warning" effect="plain" round>研讨室 · 整间使用</el-tag>
          <el-button size="small" @click="openRepair">报告故障</el-button>
          <el-tag type="success" effect="dark" round>空闲 {{ map?.freeCount ?? '-' }} 座</el-tag>
        </div>
      </div>

      <el-alert
        v-if="isSeminar"
        type="warning"
        :closable="false"
        show-icon
        class="seminar-tip"
        title="研讨室需 4 人以上使用，且整间占用"
        description="点任意空闲座位即可预约整间：填写 3 位以上同行同学的学号，系统会给每人发一条邀请；同学在“我的预约”里确认后名额才生效。开始前 15 分钟若确认人数不足 4 人，整队自动解散并扣发起人 5 分。"
      />

      <div class="toolbar">
        <el-date-picker
          v-model="date"
          type="date"
          value-format="YYYY-MM-DD"
          placeholder="选择日期"
          :disabled-date="disabledDate"
          :clearable="false"
          style="width: 160px"
        />
        <el-select v-model="start" placeholder="开始" style="width: 120px" @change="onStartChange">
          <el-option v-for="t in startOptions" :key="t" :label="t" :value="t" />
        </el-select>
        <span class="dash">至</span>
        <el-select v-model="end" placeholder="结束" style="width: 140px">
          <el-option v-for="t in endOptions" :key="t" :label="t" :value="t" />
        </el-select>
        <span class="duration" v-if="priceText">{{ priceText }}</span>
      </div>
    </el-card>

    <el-card shadow="never" class="panel" v-loading="loading">
      <div class="legend">
        <span><i style="background:#fff;border:1px solid #c8d4ea"></i>空闲</span>
        <span><i style="background:#eceef3;border:1px solid #dfe2ea"></i>已被预约</span>
        <span><i style="background:#e8f0ff;border:1px solid #2c6bed"></i>我的预约</span>
        <span><i style="background:repeating-linear-gradient(45deg,#f7f7f9,#f7f7f9 4px,#eceef3 4px,#eceef3 8px);border:1px solid #e2e5ec"></i>维修中</span>
      </div>

      <div class="filter-bar">
        <span class="filter-label">座位筛选</span>
        <el-checkbox-group v-model="filters" size="small">
          <el-checkbox-button v-for="(label, key) in TAG_LABELS" :key="key" :label="key">
            {{ label }}
          </el-checkbox-button>
        </el-checkbox-group>
        <span class="filter-result" v-if="filters.length">
          符合条件 {{ matchCount }} 座（灰掉的不可选）
        </span>
        <el-button v-if="filters.length" link size="small" @click="filters = []">清除</el-button>
      </div>

      <div
        v-if="map"
        class="seat-grid"
        :style="{ gridTemplateColumns: `repeat(${map.colCount}, minmax(0, 1fr))` }"
      >
        <div
          v-for="seat in map.seats"
          :key="seat.id"
          class="seat"
          :class="[
            seat.status.toLowerCase(),
            seatClass(seat),
            { selected: selected && selected.id === seat.id }
          ]"
          :title="`${seat.code} · ${statusText[seat.status] || seat.status}${seat.note ? ' · ' + seat.note : ''}`"
          @click="clickSeat(seat)"
        >
          <span class="code">{{ seat.code }}</span>
          <span class="tags" v-if="seat.tags && seat.tags.length">
            <i v-for="t in seat.tags" :key="t" :class="'tag-' + t.toLowerCase()">{{ TAG_LABELS[t]?.slice(0, 2) }}</i>
          </span>
        </div>
      </div>

      <el-empty v-else description="暂无座位数据" />
    </el-card>

    <el-dialog v-model="dialog" :title="isSeminar ? '研讨室组队预约' : '确认预约'" width="460px">
      <el-descriptions :column="1" border v-if="selected">
        <el-descriptions-item label="阅览室">{{ room.name }}</el-descriptions-item>
        <el-descriptions-item :label="isSeminar ? '发起人座位' : '座位'">{{ selected.code }}</el-descriptions-item>
        <el-descriptions-item label="日期">{{ date }}</el-descriptions-item>
        <el-descriptions-item label="时段">{{ start }} - {{ end }}</el-descriptions-item>
      </el-descriptions>

      <div v-if="isSeminar" class="member-box">
        <div class="member-head">
          <span>同行同学学号</span>
          <el-tag :type="partyTotal >= 4 ? 'success' : 'danger'" size="small" effect="plain">
            当前 {{ partyTotal }} 人（含自己）{{ partyTotal >= 4 ? '· 已满足 4 人' : '· 还差 ' + (4 - partyTotal) + ' 人' }}
          </el-tag>
        </div>
        <el-input
          v-model="memberText"
          type="textarea"
          :rows="3"
          placeholder="填同学学号，用空格或逗号分隔，例如：2023002 2023003 2023004"
        />
        <div class="member-hint">
          学号会在提交时校验：必须存在、是该时段没课没约的同学；被邀请的人不占座，只有点了“接受”才生效。
        </div>
      </div>

      <div class="dialog-tip">开始后 15 分钟内需签到，逾期将记违约并扣 10 分</div>
      <template #footer>
        <el-button @click="dialog = false">再想想</el-button>
        <el-button type="primary" :loading="submitting" @click="confirmBook">
          {{ isSeminar ? '发送邀请并预约' : '确认预约' }}
        </el-button>
      </template>
    </el-dialog>
    <el-dialog v-model="repairVisible" title="报告座位故障" width="420px">
      <el-form label-width="72px">
        <el-form-item label="座位">
          <el-select v-model="repairSeatId" filterable placeholder="选择出问题的座位" style="width: 100%">
            <el-option
              v-for="s in map?.seats || []"
              :key="s.id"
              :label="`${s.code}（${statusText[s.status]}）`"
              :value="s.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="问题描述">
          <el-input
            v-model="repairText"
            type="textarea"
            :rows="3"
            maxlength="200"
            show-word-limit
            placeholder="例如：桌面插座没电、椅背断裂、台灯不亮"
          />
        </el-form-item>
      </el-form>
      <div class="dialog-tip">提交后管理员受理，座位会暂时转为维修中，修好后自动恢复可约</div>
      <template #footer>
        <el-button @click="repairVisible = false">取消</el-button>
        <el-button type="primary" :loading="repairing" @click="submitRepair">提交报修</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.back {
  margin-bottom: 16px;
}

.panel {
  border-radius: 14px;
  margin-bottom: 16px;
}

.panel-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.head-right {
  display: flex;
  align-items: center;
  gap: 10px;
}

.room-name {
  font-size: 18px;
  font-weight: 600;
}

.room-sub {
  color: #8a91a3;
  font-size: 13px;
  margin-top: 4px;
}

.toolbar {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 18px;
  flex-wrap: wrap;
}

.dash {
  color: #8a91a3;
}

.duration {
  font-size: 13px;
  color: #5b6478;
}

.legend {
  display: flex;
  gap: 18px;
  align-items: center;
  font-size: 13px;
  color: #5b6478;
  flex-wrap: wrap;
}

/* ===== 座位筛选 ===== */
.filter-bar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 14px;
  padding-top: 14px;
  border-top: 1px dashed #e8eaf0;
  flex-wrap: wrap;
}

.filter-label {
  font-size: 13px;
  color: #5b6478;
}

.filter-result {
  font-size: 12px;
  color: #2c6bed;
}

/* 命中筛选的座位描一圈，其余灰掉，一眼能扫出可选区域 */
.seat.hit {
  outline: 2px solid #2c6bed;
  outline-offset: 1px;
}

.seat.dim {
  opacity: 0.28;
  filter: grayscale(1);
  pointer-events: none;
}

.seat .code {
  font-size: 13px;
  margin-bottom: 8px;
}

.seat .tags {
  position: absolute;
  left: 4px;
  bottom: 2px;
  display: flex;
  gap: 2px;
  font-size: 9px;
  line-height: 1;
  font-style: normal;
}

.seat .tags i {
  font-style: normal;
  padding: 1px 2px;
  border-radius: 3px;
  background: #eef4ff;
  color: #2c6bed;
}

.seat .tags .tag-plug {
  background: #fff3e6;
  color: #d98520;
}

.seat .tags .tag-quiet {
  background: #eaf6ef;
  color: #2f9e5e;
}

.dialog-tip {
  margin-top: 12px;
  font-size: 12px;
  color: #e6a23c;
}

.seminar-tip {
  margin-top: 14px;
  border-radius: 10px;
}

.member-box {
  margin-top: 16px;
}

.member-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 13px;
  color: #5b6478;
  margin-bottom: 8px;
}

.member-hint {
  margin-top: 8px;
  font-size: 12px;
  color: #9aa0ad;
  line-height: 1.6;
}
</style>
