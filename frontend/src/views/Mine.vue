<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { reservationApi } from '../api'
import { userStore } from '../store/user'

const list = ref([])
const loading = ref(false)

const tagType = {
  BOOKED: 'warning',
  CHECKED_IN: 'success',
  COMPLETED: 'info',
  CANCELLED: 'info',
  NO_SHOW: 'danger'
}

const activeCount = computed(() => list.value.filter((r) => r.status === 'BOOKED' || r.status === 'CHECKED_IN').length)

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

onMounted(load)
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
          </div>
          <div class="line2">{{ item.date }} · {{ item.start }} - {{ item.end }}</div>
          <div class="line3" v-if="item.checkinAt">签到时间 {{ item.checkinAt }}</div>
        </div>

        <div class="actions">
          <el-button
            v-if="item.canCheckin"
            type="primary"
            size="small"
            @click="checkin(item)"
          >签到</el-button>
          <el-button
            v-if="item.canCancel"
            size="small"
            @click="cancel(item)"
          >取消</el-button>
        </div>
      </div>
    </el-card>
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

.actions {
  display: flex;
  gap: 8px;
}
</style>
