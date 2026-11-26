<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { roomApi } from '../api'

const router = useRouter()
const rooms = ref([])
const loading = ref(false)

const typeTag = { STUDY: '', READING: 'success', SEMINAR: 'warning' }
const typeText = { STUDY: '自习室', READING: '阅览室', SEMINAR: '研讨室' }

// 按楼层分组，6 层楼一眼能看清每层有什么
const floors = computed(() => {
  const map = new Map()
  rooms.value.forEach((r) => {
    if (!map.has(r.floor)) map.set(r.floor, [])
    map.get(r.floor).push(r)
  })
  return [...map.entries()].sort((a, b) => a[0] - b[0]).map(([floor, list]) => ({ floor, list }))
})

const totalSeats = computed(() => rooms.value.reduce((sum, r) => sum + (r.seatCount || 0), 0))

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
      <h2>选择自习空间</h2>
      <span class="hint">共 {{ rooms.length }} 间 · {{ totalSeats }} 个座位，点击卡片进入座位图</span>
    </div>

    <el-empty v-if="!loading && rooms.length === 0" description="暂无开放的阅览室" />

    <div v-for="group in floors" :key="group.floor" class="floor-block">
      <div class="floor-title">
        <span class="floor-no">{{ group.floor }}F</span>
        <span class="floor-line"></span>
        <span class="floor-count">{{ group.list.length }} 间</span>
      </div>

      <div class="room-grid">
        <el-card
          v-for="room in group.list"
          :key="room.id"
          class="room-card"
          shadow="hover"
          @click="goSeats(room)"
        >
          <div class="room-top">
            <div>
              <div class="room-name">
                {{ room.name }}
                <el-tag size="small" :type="typeTag[room.type]" effect="plain" class="type-tag">
                  {{ room.typeText || typeText[room.type] }}
                </el-tag>
              </div>
              <div class="room-desc">{{ room.description }}</div>
            </div>
            <el-tag type="success" effect="plain" round>{{ room.seatCount }} 座</el-tag>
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

.floor-block {
  margin-bottom: 26px;
}

.floor-title {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 14px;
}

.floor-no {
  font-size: 15px;
  font-weight: 700;
  color: #2c6bed;
  background: #eef4ff;
  border-radius: 8px;
  padding: 3px 10px;
}

.floor-line {
  flex: 1;
  height: 1px;
  background: #eef0f5;
}

.floor-count {
  font-size: 12px;
  color: #9aa0ad;
}

.room-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(320px, 1fr));
  gap: 18px;
}

.room-card {
  border-radius: 14px;
  cursor: pointer;
  transition: transform 0.18s;
}

.room-card:hover {
  transform: translateY(-2px);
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
  display: flex;
  align-items: center;
  gap: 8px;
}

.type-tag {
  font-weight: 400;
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
