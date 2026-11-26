<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { authApi } from '../api'
import { setUser, clearUser } from '../store/user'

const router = useRouter()
const loading = ref(false)
const form = reactive({ studentNo: 'admin', password: 'admin123' })

async function submit() {
  if (!form.studentNo || !form.password) {
    ElMessage.warning('请输入管理员账号和密码')
    return
  }
  loading.value = true
  try {
    const user = await authApi.login({ studentNo: form.studentNo, password: form.password })
    // 学生账号从这里进不去，避免"以为自己进了管理端其实是学生视角"
    if (user.role !== 'ADMIN') {
      await authApi.logout().catch(() => {})
      clearUser()
      ElMessage.error('该账号不是管理员，请使用管理员账号登录')
      return
    }
    setUser(user)
    ElMessage.success(`欢迎回来，${user.name}`)
    router.push('/admin')
  } catch (e) {
    // 失败提示已由请求拦截器统一弹出
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="admin-login">
    <div class="bg-grid"></div>
    <el-card class="login-card" shadow="always">
      <div class="badge">ADMIN</div>
      <div class="title">座位预约 · 管理后台</div>
      <div class="subtitle">预约调度 / 座位维护 / 用户信用 / 报修工单</div>

      <el-form label-position="top" @submit.prevent>
        <el-form-item label="管理员账号">
          <el-input v-model="form.studentNo" placeholder="请输入管理员账号" size="large" clearable />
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
          进入后台
        </el-button>
      </el-form>

      <div class="tips">
        演示管理员：admin / admin123<br />
        学生账号无法从此入口登录
      </div>
      <el-button link class="back" @click="router.push('/login')">返回学生端登录</el-button>
    </el-card>
  </div>
</template>

<style scoped>
.admin-login {
  position: relative;
  min-height: calc(100vh - 64px);
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(140deg, #12213c 0%, #1b3358 55%, #0f1b2e 100%);
  margin: -20px;
  padding: 20px;
  overflow: hidden;
}

.bg-grid {
  position: absolute;
  inset: 0;
  background-image: linear-gradient(rgba(255, 255, 255, 0.04) 1px, transparent 1px),
    linear-gradient(90deg, rgba(255, 255, 255, 0.04) 1px, transparent 1px);
  background-size: 36px 36px;
}

.login-card {
  position: relative;
  width: 400px;
  border: none;
  border-radius: 16px;
  box-shadow: 0 18px 50px rgba(6, 14, 28, 0.45);
}

.badge {
  display: inline-block;
  font-size: 11px;
  letter-spacing: 2px;
  color: #2c6bed;
  background: #eef4ff;
  padding: 2px 8px;
  border-radius: 4px;
  margin-bottom: 12px;
}

.title {
  font-size: 20px;
  font-weight: 700;
  color: #1f2430;
}

.subtitle {
  font-size: 12px;
  color: #8a91a3;
  margin-top: 6px;
  margin-bottom: 22px;
}

.login-btn {
  width: 100%;
  margin-top: 6px;
}

.tips {
  margin-top: 18px;
  font-size: 12px;
  color: #9aa0ad;
  line-height: 1.7;
}

.back {
  margin-top: 6px;
  font-size: 12px;
}
</style>
