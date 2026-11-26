<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { authApi } from '../api'
import { setUser } from '../store/user'

const router = useRouter()
const loading = ref(false)
const form = reactive({ studentNo: '2023001', password: '123456' })

async function submit() {
  if (!form.studentNo || !form.password) {
    ElMessage.warning('请输入学号和密码')
    return
  }
  loading.value = true
  try {
    const user = await authApi.login({ studentNo: form.studentNo, password: form.password })
    setUser(user)
    ElMessage.success(`欢迎回来，${user.name}`)
    // 管理员直接进管理后台，学生进选座页
    router.push(user.role === 'ADMIN' ? '/admin' : '/rooms')
  } catch (e) {
    // 失败提示已由请求拦截器统一弹出
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login-wrap">
    <el-card class="login-card" shadow="never">
      <div class="title">图书馆座位预约</div>
      <div class="subtitle">校园自习有位可约，不用再提前去占座</div>

      <el-form label-position="top" @submit.prevent>
        <el-form-item label="学号 / 账号">
          <el-input v-model="form.studentNo" placeholder="请输入学号" size="large" clearable />
        </el-form-item>
        <el-form-item label="密码">
          <el-input
            v-model="form.password"
            type="password"
            placeholder="请输入密码"
            size="large"
            show-password
            @keyup.enter="submit"
          />
        </el-form-item>
        <el-button type="primary" size="large" class="login-btn" :loading="loading" @click="submit">
          登录
        </el-button>
      </el-form>

      <div class="tips">
        演示账号：2023001 / 2023002 / 2023003，密码 123456<br />
        管理员：admin / admin123
      </div>

      <div class="admin-entry">
        <el-button link type="primary" @click="router.push('/admin/login')">
          管理员登录 →
        </el-button>
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.login-wrap {
  min-height: 80vh;
  display: flex;
  align-items: center;
  justify-content: center;
}

.login-card {
  width: 380px;
  padding: 12px 8px;
  border-radius: 16px;
}

.title {
  font-size: 22px;
  font-weight: 700;
  color: #2c6bed;
  text-align: center;
}

.subtitle {
  text-align: center;
  color: #8a91a3;
  font-size: 13px;
  margin: 8px 0 24px;
}

.login-btn {
  width: 100%;
  margin-top: 8px;
}

.tips {
  margin-top: 18px;
  font-size: 12px;
  color: #9aa0ad;
  text-align: center;
}

.admin-entry {
  text-align: center;
  margin-top: 6px;
}
</style>
