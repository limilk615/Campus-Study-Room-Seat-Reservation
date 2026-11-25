<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { roomApi } from '../api'

const router = useRouter()
const rooms = ref([])
const loading = ref(false)

async function load() {
  loading.value = true
  try {
    rooms.value = await roomApi.list()
  } catch (e) {
    // 提示已统一弹出
  } finally {
    loading.value = false
  }
}

function goSeats(room) {
  router.push(`/rooms/${room.id}/seats`)
}

onMounted(load)
</script>

<template>
  <div v-loading="loading">
    <div class="page-head">
      <h2>选择阅览室</h2>
      <span class="hint">点击卡片进入座位图，选择日期和时段后即可预约</span>
    </div>

    <el-empty v-if="!loading && rooms.length === 0" description="暂无开放的阅览室" />

    <div class="room-grid">
      <el-card v-for="room in rooms" :key="room.id" class="room-card" shadow="hover" @click="goSeats(room)">
        <div class="room-top">
          <div>
            <div class="room-name">{{ room.name }}</div>
            <div class="room-desc">{{ room.description }}</div>
          </div>
          <el-tag type="success" effect="plain">{{ room.seatCount }} 座</el-tag>
        </div>

        <div class="room-meta">
          <span>📍 {{ room.building }} {{ room.floor }} 楼</span>
          <span>🕗 {{ room.openTime }} - {{ room.closeTime }}</span>
          <span>⏱ 每 {{ room.slotMinutes }} 分钟一档</span>
        </div>

        <div class="room-foot">
          <span class="grid-tip">{{ room.rowCount }} 排 × {{ room.colCount }} 列</span>
          <el-button type="primary" plain size="small">进入选座 →</el-button>
        </div>
      </el-card>
    </div>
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

.hint {
  color: #8a91a3;
  font-size: 13px;
}

.room-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(320px, 1fr));
  gap: 18px;
}

.room-card {
  border-radius: 14px;
  cursor: pointer;
}

.room-top {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
}

.room-name {
  font-size: 17px;
  font-weight: 600;
}

.room-desc {
  color: #8a91a3;
  font-size: 13px;
  margin-top: 6px;
}

.room-meta {
  margin-top: 16px;
  display: flex;
  flex-direction: column;
  gap: 6px;
  font-size: 13px;
  color: #5b6478;
}

.room-foot {
  margin-top: 18px;
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.grid-tip {
  font-size: 12px;
  color: #9aa0ad;
}
</style>
