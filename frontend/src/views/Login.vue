<script setup>
import { computed, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { authApi } from '../api'
import { setUser, clearUser } from '../store/user'

const router = useRouter()
const loading = ref(false)

/** STUDENT 学生 / ADMIN 管理员，同一个页面切换身份 */
const role = ref('STUDENT')

const form = reactive({ studentNo: '2023001', password: '123456' })

const isAdmin = computed(() => role.value === 'ADMIN')

const DEMO = {
  STUDENT: { studentNo: '2023001', password: '123456' },
  ADMIN: { studentNo: 'admin', password: 'admin123' }
}

const tips = computed(() =>
  isAdmin.value
    ? '演示管理员：admin / admin123，登录后进入管理后台'
    : '演示学生：2023001 ~ 2023006，密码 123456；也可以自己注册'
)

function switchRole(next) {
  if (role.value === next) return
  role.value = next
  // 切身份时把账号也换成对应的演示账号，省得手动改
  form.studentNo = DEMO[next].studentNo
  form.password = DEMO[next].password
}

async function submit() {
  if (!form.studentNo || !form.password) {
    ElMessage.warning('请输入账号和密码')
    return
  }
  loading.value = true
  try {
    const user = await authApi.login({ studentNo: form.studentNo, password: form.password })
    // 身份和登录入口要对得上，否则会出现"学生混进后台"或"管理员看不到后台"
    const wantAdmin = isAdmin.value
    const isAdminAccount = user.role === 'ADMIN'
    if (wantAdmin && !isAdminAccount) {
      await authApi.logout().catch(() => {})
      clearUser()
      ElMessage.error('该账号不是管理员，请切换到「学生登录」')
      return
    }
    if (!wantAdmin && isAdminAccount) {
      await authApi.logout().catch(() => {})
      clearUser()
      ElMessage.error('这是管理员账号，请切换到「管理员登录」')
      return
    }
    setUser(user)
    ElMessage.success(`欢迎回来，${user.name}`)
    router.push(isAdminAccount ? '/admin' : '/rooms')
  } catch (e) {
    // 失败提示已由请求拦截器统一弹出
  } finally {
    loading.value = false
  }
}

// ---------- 学生注册 ----------
const registerVisible = ref(false)
const regLoading = ref(false)
const regForm = reactive({
  studentNo: '',
  name: '',
  password: '',
  confirm: ''
})

function openRegister() {
  regForm.studentNo = ''
  regForm.name = ''
  regForm.password = ''
  regForm.confirm = ''
  registerVisible.value = true
}

async function submitRegister() {
  if (!regForm.studentNo || !regForm.name || !regForm.password) {
    ElMessage.warning('学号、姓名、密码都要填')
    return
  }
  if (!/^[A-Za-z0-9]{4,20}$/.test(regForm.studentNo.trim())) {
    ElMessage.warning('学号只能是 4-20 位字母或数字')
    return
  }
  if (regForm.password.length < 6) {
    ElMessage.warning('密码至少 6 位')
    return
  }
  if (regForm.password !== regForm.confirm) {
    ElMessage.warning('两次输入的密码不一致')
    return
  }
  regLoading.value = true
  try {
    const user = await authApi.register({
      studentNo: regForm.studentNo.trim(),
      name: regForm.name.trim(),
      password: regForm.password
    })
    setUser(user)
    registerVisible.value = false
    ElMessage.success(`注册成功，已自动登录：${user.name}`)
    router.push('/rooms')
  } catch (e) {
    // 提示由拦截器统一弹出（学号重复、格式不对等）
  } finally {
    regLoading.value = false
  }
}
</script>

<template>
  <div class="login-wrap">
    <el-card class="login-card" shadow="never">
      <div class="title">图书馆座位预约</div>
      <div class="subtitle">校园自习有位可约，不用再提前去占座</div>

      <!-- 身份切换：学生 / 管理员 -->
      <div class="role-switch">
        <button
          type="button"
          class="role-btn"
          :class="{ active: role === 'STUDENT' }"
          @click="switchRole('STUDENT')"
        >
          学生登录
        </button>
        <button
          type="button"
          class="role-btn"
          :class="{ active: role === 'ADMIN' }"
          @click="switchRole('ADMIN')"
        >
          管理员登录
        </button>
      </div>

      <el-form label-position="top" @submit.prevent>
        <el-form-item :label="isAdmin ? '管理员账号' : '学号 / 账号'">
          <el-input v-model="form.studentNo" placeholder="请输入账号" size="large" clearable />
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
          {{ isAdmin ? '进入管理后台' : '登录' }}
        </el-button>
      </el-form>

      <div class="tips" v-if="isAdmin">{{ tips }}</div>

      <div class="register-row" v-if="!isAdmin">
        <span>还没有账号？</span>
        <el-button link type="primary" @click="openRegister">学生注册</el-button>
        <span class="muted">（学号即登录账号）</span>
      </div>

      <div class="role-hint" v-if="isAdmin">
        管理后台包含：预约管理 / 座位维护 / 用户信用 / 报修工单
      </div>
    </el-card>

    <el-dialog v-model="registerVisible" title="学生注册" width="420px">
      <el-form label-position="top">
        <el-form-item label="学号（登录账号）">
          <el-input v-model="regForm.studentNo" placeholder="4-20 位字母或数字，例如 2023007" size="large" clearable />
        </el-form-item>
        <el-form-item label="姓名">
          <el-input v-model="regForm.name" placeholder="用于签到核对和管理端列表" size="large" clearable />
        </el-form-item>
        <el-form-item label="密码">
          <el-input v-model="regForm.password" type="password" placeholder="至少 6 位，不能与学号相同" size="large" show-password />
        </el-form-item>
        <el-form-item label="确认密码">
          <el-input
            v-model="regForm.confirm"
            type="password"
            placeholder="再输一次"
            size="large"
            show-password
            @keyup.enter="submitRegister"
          />
        </el-form-item>
      </el-form>
      <div class="reg-tip">
        注册后自动登录，初始信用分 100 分；管理员账号不开放自助注册。
      </div>
      <template #footer>
        <el-button @click="registerVisible = false">取消</el-button>
        <el-button type="primary" :loading="regLoading" @click="submitRegister">注册并登录</el-button>
      </template>
    </el-dialog>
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
  width: 400px;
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
  margin: 8px 0 20px;
}

/* 两段式切换条 */
.role-switch {
  display: flex;
  background: #f2f4f9;
  border-radius: 10px;
  padding: 4px;
  margin-bottom: 20px;
}

.role-btn {
  flex: 1;
  border: none;
  background: transparent;
  padding: 9px 0;
  font-size: 14px;
  color: #5b6478;
  border-radius: 8px;
  cursor: pointer;
  transition: all 0.18s;
  font-family: inherit;
}

.role-btn.active {
  background: #fff;
  color: #2c6bed;
  font-weight: 600;
  box-shadow: 0 2px 8px rgba(44, 107, 237, 0.16);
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

.role-hint {
  margin-top: 10px;
  font-size: 12px;
  color: #2c6bed;
  text-align: center;
  background: #eef4ff;
  border-radius: 8px;
  padding: 8px;
}

.register-row {
  margin-top: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 2px;
  font-size: 12px;
  color: #8a91a3;
}

.register-row .muted {
  color: #b3b8c4;
}

.reg-tip {
  margin-top: 4px;
  font-size: 12px;
  color: #9aa0ad;
  line-height: 1.6;
}
</style>
