<template>
  <div class="app-shell" :class="stage">
    <!-- 落地页 -->
    <section v-if="stage === 'landing'" class="landing">
      <div class="landing-overlay"></div>
      <div class="landing-content">
        <p class="eyebrow">Yes / No 推理小游戏</p>
        <h1>AI 脑筋急转弯</h1>
        <p class="sub">
          一键开局，AI 提出谜题，你用“是 / 否 / 与此无关”问出真相。
          历史对话随时可查，随时再战一局。
        </p>
        <div class="cta-row">
          <button class="btn primary" :disabled="starting" @click="startGame">
            {{ starting ? '正在生成房间…' : '开始游戏' }}
          </button>
          <button class="btn ghost" :disabled="starting" @click="goToHistory">
            查看历史
          </button>
        </div>
        <p v-if="messageTip" class="tip">{{ messageTip }}</p>
      </div>
    </section>

    <!-- 聊天页 -->
    <section v-else class="chat-screen">
      <aside class="history-panel">
        <div class="history-title">历史对话</div>
        <div class="history-scroll">
          <div
            v-for="room in rooms"
            :key="room.roomId"
            class="history-item"
            :class="{ active: activeRoom && activeRoom.roomId === room.roomId }"
            @click="openRoom(room.roomId)"
          >
            <div class="history-id">对话 {{ room.roomId }}</div>
            <div class="history-time">{{ formatTime(room.updatedAt) }}</div>
            <div class="history-snippet" v-if="room.lastMessage">
              {{ room.lastMessage }}
            </div>
          </div>
          <div v-if="rooms.length === 0" class="history-empty">
            暂无记录，开一局试试吧
          </div>
        </div>
      </aside>

      <section class="chat-area">
        <header class="chat-header">
          <div>
            <div class="title">AI 脑筋急转弯</div>
            <div class="meta">
              房间号：{{ activeRoom?.roomId || '——' }}
              <span v-if="isFinished" class="status finished">已结束</span>
            </div>
          </div>
          <div class="header-actions">
            <button class="btn ghost small" :disabled="starting" @click="startGame">
              {{ starting ? '开局中…' : '新开一局' }}
            </button>
            <div class="avatar">
              <span>AI</span>
            </div>
          </div>
        </header>

        <div class="chat-body" ref="chatBody">
          <div v-if="!activeRoom || messages.length === 0" class="placeholder">
            点击“新开一局”或在左侧选择一条历史记录开始。
          </div>
          <div
            v-for="(msg, index) in messages"
            :key="index"
            class="bubble-row"
            :class="msg.role"
          >
            <div class="avatar tiny" v-if="msg.role === 'assistant'">🤖</div>
            <div class="avatar tiny user" v-else>你</div>
            <div class="bubble" :class="msg.role">
              <div class="bubble-content">{{ msg.content }}</div>
              <div class="bubble-time">{{ formatTime(msg.createdAt) }}</div>
            </div>
          </div>
        </div>

        <footer class="composer">
          <div class="composer-controls">
            <button class="btn start small" :disabled="sending || starting" @click="startGame">
              开始
            </button>
            <button
              class="btn danger small"
              :disabled="!activeRoom || isFinished || sending"
              @click="endGame"
            >
              结束
            </button>
          </div>
          <input
            v-model="draft"
            class="input"
            type="text"
            :placeholder="isFinished ? '本局已结束，点击新开一局' : '请输入内容，按 Enter 发送'"
            :disabled="!activeRoom || isFinished"
            @keyup.enter.exact.prevent="sendMessage"
          />
          <button
            class="btn primary send"
            :disabled="!draft || sending || !activeRoom || isFinished"
            @click="sendMessage"
          >
            {{ sending ? '发送中…' : '发送' }}
          </button>
        </footer>
        <p v-if="messageTip" class="tip inline">{{ messageTip }}</p>
      </section>
    </section>
  </div>
</template>

<script>
import axios from 'axios'
import { computed, nextTick, onMounted, ref } from 'vue'

const api = axios.create({ baseURL: '/api' })

export default {
  name: 'App',
  setup() {
    const stage = ref('landing')
    const rooms = ref([])
    const activeRoom = ref(null)
    const draft = ref('')
    const sending = ref(false)
    const starting = ref(false)
    const messageTip = ref('')
    const chatBody = ref(null)

    const messages = computed(() => activeRoom.value?.messages || [])
    const isFinished = computed(() => activeRoom.value?.status === 'FINISHED')

    const formatTime = (value) => {
      if (!value) return ''
      try {
        const date = new Date(value)
        return date.toLocaleString('zh-CN', {
          hour12: false,
          month: '2-digit',
          day: '2-digit',
          hour: '2-digit',
          minute: '2-digit'
        })
      } catch (e) {
        return ''
      }
    }

    const scrollToBottom = async () => {
      await nextTick()
      const el = chatBody.value
      if (el) {
        el.scrollTop = el.scrollHeight
      }
    }

    const loadRooms = async () => {
      try {
        const res = await api.get('/rooms')
        rooms.value = res.data || []
      } catch (e) {
        messageTip.value = '无法获取历史对话，请稍后重试'
      }
    }

    const startGame = async () => {
      starting.value = true
      messageTip.value = ''
      try {
        const res = await api.post('/rooms')
        activeRoom.value = res.data
        stage.value = 'chat'
        await loadRooms()
        await scrollToBottom()
      } catch (e) {
        messageTip.value = '开局失败，请检查后端是否已启动'
      } finally {
        starting.value = false
      }
    }

    const goToHistory = () => {
      stage.value = 'chat'
    }

    const openRoom = async (roomId) => {
      try {
        const res = await api.get(`/rooms/${roomId}`)
        activeRoom.value = res.data
        stage.value = 'chat'
        await scrollToBottom()
      } catch (e) {
        messageTip.value = '打开对话失败'
      }
    }

    const sendMessage = async () => {
      if (!draft.value || !activeRoom.value || isFinished.value) return
      sending.value = true
      messageTip.value = ''
      try {
        const res = await api.post(`/rooms/${activeRoom.value.roomId}/chat`, {
          content: draft.value
        })
        activeRoom.value = res.data
        draft.value = ''
        await loadRooms()
        await scrollToBottom()
      } catch (e) {
        messageTip.value = '发送失败，请稍后再试'
      } finally {
        sending.value = false
      }
    }

    const endGame = async () => {
      if (!activeRoom.value) return
      sending.value = true
      messageTip.value = ''
      try {
        const res = await api.post(`/rooms/${activeRoom.value.roomId}/end`)
        activeRoom.value = res.data
        await loadRooms()
        await scrollToBottom()
      } catch (e) {
        messageTip.value = '结束失败'
      } finally {
        sending.value = false
      }
    }

    onMounted(() => {
      loadRooms()
    })

    return {
      stage,
      rooms,
      activeRoom,
      messages,
      isFinished,
      draft,
      sending,
      starting,
      messageTip,
      chatBody,
      formatTime,
      startGame,
      goToHistory,
      openRoom,
      sendMessage,
      endGame
    }
  }
}
</script>

<style>
@import url('https://fonts.googleapis.com/css2?family=Nunito:wght@600;700;800&family=Noto+Sans+SC:wght@500;700&display=swap');

:root,
html,
body,
#app {
  height: 100%;
}

#app {
  margin: 0;
}

.app-shell {
  min-height: 100vh;
  font-family: 'Nunito', 'Noto Sans SC', 'PingFang SC', 'Microsoft YaHei', sans-serif;
  color: #fff;
  background: linear-gradient(135deg, #4c6fff, #8a5adf);
}

.landing {
  position: relative;
  display: grid;
  place-items: center;
  height: 100vh;
  overflow: hidden;
  text-align: center;
}

.landing-overlay {
  position: absolute;
  inset: 0;
  background: radial-gradient(circle at 20% 20%, rgba(255, 255, 255, 0.08), transparent 35%),
    radial-gradient(circle at 80% 20%, rgba(255, 255, 255, 0.05), transparent 30%),
    radial-gradient(circle at 50% 80%, rgba(0, 0, 0, 0.08), transparent 40%);
}

.landing-content {
  position: relative;
  max-width: 640px;
  padding: 48px 64px;
  border-radius: 28px;
  background: rgba(255, 255, 255, 0.08);
  box-shadow: 0 20px 80px rgba(0, 0, 0, 0.25);
  backdrop-filter: blur(8px);
}

.eyebrow {
  letter-spacing: 0.12em;
  text-transform: uppercase;
  color: rgba(255, 255, 255, 0.82);
  margin-bottom: 12px;
  font-size: 14px;
}

h1 {
  font-size: 48px;
  margin: 0 0 12px;
  font-weight: 800;
}

.sub {
  color: rgba(255, 255, 255, 0.86);
  line-height: 1.6;
  margin: 0 auto 24px;
}

.cta-row {
  display: flex;
  justify-content: center;
  gap: 12px;
  margin-bottom: 12px;
}

.btn {
  border: none;
  border-radius: 999px;
  padding: 12px 24px;
  font-weight: 700;
  cursor: pointer;
  transition: transform 0.2s ease, box-shadow 0.2s ease;
}

.btn:disabled {
  cursor: not-allowed;
  opacity: 0.7;
  transform: none;
  box-shadow: none;
}

.btn.primary {
  background: linear-gradient(135deg, #3da1ff, #4b6bff);
  color: #fff;
  box-shadow: 0 10px 30px rgba(61, 161, 255, 0.35);
}

.btn.ghost {
  background: rgba(255, 255, 255, 0.12);
  color: #fff;
  border: 1px solid rgba(255, 255, 255, 0.3);
}

.btn.danger {
  background: #ff6b6b;
  color: #fff;
}

.btn.small {
  padding: 10px 16px;
}

.btn.send {
  min-width: 92px;
}

.btn:hover:not(:disabled) {
  transform: translateY(-1px);
  box-shadow: 0 12px 32px rgba(0, 0, 0, 0.15);
}

.tip {
  color: #ffe9a3;
  margin-top: 12px;
}

.tip.inline {
  margin: 10px 0 0 4px;
  color: #d7e3ff;
}

.chat-screen {
  display: grid;
  grid-template-columns: 280px 1fr;
  height: 100vh;
  background: #f5f7fb;
  color: #1e1f24;
}

.history-panel {
  background: linear-gradient(180deg, #4b6bff, #7f5bff);
  color: #fff;
  padding: 18px 14px 14px;
  display: flex;
  flex-direction: column;
}

.history-title {
  font-weight: 800;
  letter-spacing: 0.08em;
  margin-bottom: 12px;
}

.history-scroll {
  flex: 1;
  overflow-y: auto;
  display: grid;
  gap: 10px;
}

.history-item {
  padding: 12px;
  border-radius: 14px;
  background: rgba(255, 255, 255, 0.12);
  border: 1px solid rgba(255, 255, 255, 0.15);
  cursor: pointer;
  transition: transform 0.2s ease, background 0.2s ease;
}

.history-item:hover {
  transform: translateX(2px);
}

.history-item.active {
  background: rgba(255, 255, 255, 0.25);
  box-shadow: 0 10px 30px rgba(0, 0, 0, 0.1);
}

.history-id {
  font-weight: 700;
}

.history-time {
  font-size: 12px;
  opacity: 0.85;
  margin: 4px 0;
}

.history-snippet {
  font-size: 12px;
  opacity: 0.9;
  line-height: 1.4;
}

.history-empty {
  font-size: 13px;
  opacity: 0.8;
  text-align: center;
  margin-top: 20px;
}

.chat-area {
  display: flex;
  flex-direction: column;
  background: #f5f7fb;
  position: relative;
}

.chat-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 18px 20px;
  background: linear-gradient(135deg, #4c6fff, #8a5adf);
  color: #fff;
}

.title {
  font-weight: 800;
  font-size: 18px;
}

.meta {
  font-size: 13px;
  opacity: 0.9;
  margin-top: 4px;
}

.status.finished {
  background: rgba(0, 0, 0, 0.18);
  padding: 4px 10px;
  border-radius: 999px;
  margin-left: 8px;
  font-size: 12px;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 12px;
}

.avatar {
  width: 40px;
  height: 40px;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.2);
  display: grid;
  place-items: center;
  font-weight: 800;
  color: #fff;
}

.avatar.tiny {
  width: 34px;
  height: 34px;
  font-size: 14px;
  color: #4c6fff;
  background: #e8edff;
}

.avatar.tiny.user {
  background: #fff1e5;
  color: #ff7a59;
}

.chat-body {
  flex: 1;
  padding: 20px 20px 140px;
  overflow-y: auto;
  background: #f5f7fb;
}

.placeholder {
  color: #9ca4b5;
  text-align: center;
  margin-top: 40px;
}

.bubble-row {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  margin-bottom: 14px;
}

.bubble-row.user {
  flex-direction: row-reverse;
}

.bubble {
  max-width: 70%;
  padding: 12px 14px;
  border-radius: 14px;
  background: #fff;
  box-shadow: 0 10px 30px rgba(0, 0, 0, 0.08);
}

.bubble.assistant {
  background: #ecf1ff;
  border: 1px solid #d8e3ff;
}

.bubble.user {
  background: #fff;
  border: 1px solid #f0e0ff;
}

.bubble-content {
  color: #1e1f24;
  line-height: 1.6;
}

.bubble-time {
  margin-top: 6px;
  font-size: 12px;
  color: #8c93a5;
}

.composer {
  display: grid;
  grid-template-columns: 160px minmax(0, 1fr) 120px;
  gap: 12px;
  padding: 14px 20px;
  background: #f8f9fd;
  border-top: 1px solid #e5e8f0;
  align-items: center;
  position: sticky;
  bottom: 0;
  z-index: 5;
}

.composer-controls {
  display: flex;
  gap: 8px;
}

.btn.start {
  background: linear-gradient(135deg, #52c9ff, #4c6fff);
  color: #fff;
  border: none;
  box-shadow: 0 10px 24px rgba(82, 201, 255, 0.25);
}

.input {
  width: 100%;
  padding: 12px 14px;
  border: 1px solid #d8deea;
  border-radius: 12px;
  font-size: 14px;
  outline: none;
  transition: border 0.2s ease, box-shadow 0.2s ease;
}

.input:focus {
  border-color: #4c6fff;
  box-shadow: 0 0 0 3px rgba(76, 111, 255, 0.1);
}

@media (max-width: 1024px) {
  .chat-screen {
    grid-template-columns: 1fr;
  }
  .history-panel {
    display: none;
  }
}

@media (max-width: 768px) {
  .composer {
    grid-template-columns: 1fr;
    grid-auto-rows: auto;
  }
  .composer-controls {
    order: 3;
  }
  .btn.send {
    width: 100%;
  }
  .bubble {
    max-width: 100%;
  }
}
</style>
