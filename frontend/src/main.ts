import { createApp } from 'vue'
import { createPinia } from 'pinia'
// Ant Design Vue 4 的默认导出是一个带 install() 的插件对象，app.use() 会一次性注册全部组件
import Antd from 'ant-design-vue'
// reset.css 只做最基本的浏览器样式归一化（去掉默认 margin、统一盒模型）。
// AntD 4 用 CSS-in-JS 注入组件样式，不需要再额外引入组件样式文件。
import 'ant-design-vue/dist/reset.css'
// 全局响应式样式：断点、工具类、CSS 变量。放在 AntD 之后可覆盖其默认排版
import '@/assets/styles/responsive.scss'
// 全局视觉主题：品牌色板、圆角阴影、页面通用工具类、AntD 质感微调
import '@/assets/styles/theme.scss'

import App from './App.vue'
import router from './router'

const app = createApp(App)

// 图标不走全局注册：
//   @ant-design/icons-vue 有 800+ 个组件，全量注册会把它们全部打进主包。
//   改成各组件按需 import（`import { SearchOutlined } from '@ant-design/icons-vue'`），
//   打包器只保留真正用到的那几个。
app.use(createPinia())
app.use(router)
app.use(Antd)

app.mount('#app')
