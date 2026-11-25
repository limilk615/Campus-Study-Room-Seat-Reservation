<script setup>
import { computed, onMounted, ref } from 'vue'
import { creditApi } from '../api'

const data = ref(null)
const loading = ref(false)

const typeColor = {
  CHECKIN_BONUS: '#2f9e5e',
  NO_SHOW: '#e15c5c',
  LATE_CANCEL: '#d98520',
  ADMIN_ADJUST: '#2c6bed',
  REPAIR: '#2f9e5e'
}

const banProgress = computed(() => {
  if (!data.value) return 0
  const floor = data.value.threshold
  // 以阈值为 0%、满分 100 为 100% 画进度条，视觉上更直观
  const p = ((data.value.credit - floor) / (100 - floor)) * 100
  return Math.max(0, Math.min(100, Math.round(p)))
})

const barColor = computed(() => (data.value?.credit >= 80 ? '#2f9e5e' : data.value?.credit >= 60 ? '#d98520' : '#e15c5c'))

async function load() {
  loading.value = true
  try {
    data.value = await creditApi.mine()
  } catch (e) {
    // 统一提示
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div v-loading="loading">
    <div class="page-head">
      <h2>信用记录</h2>
      <span class="sub">按时签到加分，违约扣分，跌到 60 分以下封禁 7 天</span>
    </div>

    <el-card shadow="never" class="panel" v-if="data">
      <div class="score-row">
        <div class="score-box">
          <div class="score" :style="{ color: barColor }">{{ data.credit }}</div>
          <div class="score-label">当前信用分</div>
        </div>
        <div class="score-detail">
          <el-progress :percentage="banProgress" :color="barColor" :stroke-width="12" />
          <div class="score-tip">
            <span>满分 100</span>
            <span class="floor">封禁线 {{ data.threshold }}</span>
          </div>
          <div class="warn" v-if="data.bannedUntil">
            账号已被限制预约，解封时间 {{ data.bannedUntil }}
          </div>
          <div class="ok" v-else>
            距封禁还差 <b>{{ data.pointsToBan }}</b> 分（再违约 {{ Math.ceil(data.pointsToBan / 10) }} 次会触发）
          </div>
        </div>
      </div>

      <div class="stat-row">
        <div class="stat">
          <div class="num">{{ data.noShowCount }}</div>
          <div class="label">未签到违约</div>
        </div>
        <div class="stat">
          <div class="num">{{ data.lateCancelCount }}</div>
          <div class="label">迟到取消</div>
        </div>
        <div class="stat">
          <div class="num">{{ data.banDays }}</div>
          <div class="label">封禁天数（触发后）</div>
        </div>
      </div>
    </el-card>

    <el-card shadow="never" class="panel">
      <div class="section-title">分数明细</div>
      <el-empty v-if="!loading && data && data.logs.length === 0" description="还没有信用分记录，按时签到就有加分" />

      <el-timeline v-else class="timeline">
        <el-timeline-item
          v-for="log in data?.logs || []"
          :key="log.id"
          :color="typeColor[log.type]"
          :timestamp="log.createdAt"
        >
          <div class="log-line">
            <span class="reason">{{ log.reason }}</span>
            <span class="change" :class="log.change > 0 ? 'plus' : 'minus'">
              {{ log.change > 0 ? '+' + log.change : log.change }}
            </span>
            <span class="after">{{ log.beforeScore }} → {{ log.afterScore }}</span>
          </div>
          <div class="log-sub">
            <el-tag size="small" effect="plain">{{ log.typeText }}</el-tag>
            <span v-if="log.seatCode">{{ log.date }} · {{ log.seatCode }}</span>
          </div>
        </el-timeline-item>
      </el-timeline>
    </el-card>
  </div>
</template>

<style scoped>
.page-head {
  display: flex;
  align-items: baseline;
  gap: 14px;
  margin-bottom: 20px;
}

.page-head h2 {
  margin: 0;
  font-size: 20px;
}

.sub {
  color: #8a91a3;
  font-size: 13px;
}

.panel {
  border-radius: 14px;
  margin-bottom: 16px;
}

.score-row {
  display: flex;
  gap: 36px;
  align-items: center;
  padding: 8px 0;
}

.score-box {
  text-align: center;
  min-width: 120px;
}

.score {
  font-size: 46px;
  font-weight: 700;
  line-height: 1.1;
}

.score-label {
  color: #8a91a3;
  font-size: 12px;
  margin-top: 4px;
}

.score-detail {
  flex: 1;
}

.score-tip {
  display: flex;
  justify-content: space-between;
  font-size: 12px;
  color: #8a91a3;
  margin-top: 6px;
}

.floor {
  color: #e15c5c;
}

.warn {
  margin-top: 12px;
  color: #e15c5c;
  font-size: 13px;
}

.ok {
  margin-top: 12px;
  color: #5b6478;
  font-size: 13px;
}

.ok b {
  color: #2c6bed;
}

.stat-row {
  display: flex;
  gap: 14px;
  margin-top: 18px;
  padding-top: 18px;
  border-top: 1px dashed #e8eaf0;
}

.stat {
  flex: 1;
  text-align: center;
}

.num {
  font-size: 22px;
  font-weight: 600;
  color: #1f2430;
}

.label {
  font-size: 12px;
  color: #8a91a3;
  margin-top: 4px;
}

.section-title {
  font-weight: 600;
  margin-bottom: 16px;
}

.timeline {
  padding-left: 4px;
  margin-top: 8px;
}

.log-line {
  display: flex;
  align-items: center;
  gap: 12px;
}

.reason {
  font-size: 14px;
  color: #1f2430;
}

.change {
  font-weight: 700;
  font-size: 14px;
}

.plus {
  color: #2f9e5e;
}

.minus {
  color: #e15c5c;
}

.after {
  color: #9aa0ad;
  font-size: 12px;
}

.log-sub {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 6px;
  font-size: 12px;
  color: #9aa0ad;
}
</style>
