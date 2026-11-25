<script setup>
import { onMounted, ref } from 'vue'
import { repairApi } from '../api'

const list = ref([])
const loading = ref(false)

const statusType = { PENDING: 'warning', PROCESSING: 'primary', DONE: 'success' }

async function load() {
  loading.value = true
  try {
    list.value = await repairApi.mine()
  } catch (e) {
    // 统一提示
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div>
    <div class="page-head">
      <h2>我的报修</h2>
      <span class="sub">发现座位有故障，可以在座位图里点座位后选「报告故障」</span>
    </div>

    <el-card shadow="never" class="panel" v-loading="loading">
      <el-empty v-if="!loading && list.length === 0" description="还没有报修记录">
        <el-button type="primary" @click="$router.push('/rooms')">去座位图看看</el-button>
      </el-empty>

      <div v-for="item in list" :key="item.id" class="item">
        <div class="seat-code">{{ item.seatCode }}</div>
        <div class="info">
          <div class="line1">
            <span class="room">{{ item.roomName }}</span>
            <el-tag size="small" :type="statusType[item.status]" effect="light">{{ item.statusText }}</el-tag>
          </div>
          <div class="line2">{{ item.content }}</div>
          <div class="line3">提交于 {{ item.createdAt }}</div>
          <div class="line3" v-if="item.handledAt">
            {{ item.handledBy }} 于 {{ item.handledAt }} 处理
            <span v-if="item.handleNote">：{{ item.handleNote }}</span>
          </div>
        </div>
      </div>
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
}

.item {
  display: flex;
  gap: 18px;
  align-items: flex-start;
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
  background: #fff3e6;
  color: #d98520;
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
</style>
