import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { resolve } from 'path'

export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': resolve(__dirname, 'src')
    }
  },
  server: {
    // host: true 让 Vite 监听 0.0.0.0（所有网卡），局域网内的手机才能访问
    // 默认只监听 localhost，只有本机能访问
    host: true,
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true
      },
      '/uploads': {
        target: 'http://localhost:8080',
        changeOrigin: true
      }
    }
  },
  build: {
    /**
     * 手动分包（tasks.md T084）
     *
     * 为什么值得分：
     *   默认打包只有一个 index.js（1MB 以上）。业务代码改一行，整个文件的
     *   hash 就变了，用户的浏览器缓存全部作废，下次打开要重新下载全部体积 ——
     *   而其中绝大部分是几个月都不会变的第三方库。
     *
     * 分成几块之后：
     *   - ant-design 单独一块：升级组件库才变
     *   - vue 全家桶单独一块：升级框架才变
     *   - 业务代码单独一块：每次发布都变，但体积只有几十 KB
     *
     * 另外浏览器能并行下载这几块，首屏也能更早开始解析业务代码。
     *
     * 注意：分包不会减少总字节数，只是把"必须重下的量"从 1MB+ 降到几十 KB。
     * 想真正减小体积要改成按需引入 —— 那需要 unplugin-vue-components 等
     * 构建期插件，属于依赖变更，单独做。
     */
    rollupOptions: {
      output: {
        manualChunks: (id) =>
        {
          if (!id.includes('node_modules'))
          {
            return undefined   // 业务代码交给 Vite 自己按路由拆
          }
          // 图标包单独一块：体积大且几乎不随业务变化。
          //
          // ⚠️ @ant-design/colors 和 @ant-design/icons-svg 必须跟图标包放在同一块。
          //    图标组件在模块初始化时就会读 colors 的 blue.primary；
          //    如果 colors 被分到 ant-design 块，而 ant-design 块又依赖图标块，
          //    两个 chunk 就形成循环依赖 —— 生产环境谁先执行，
          //    另一个拿到的绑定就是 undefined，直接白屏：
          //    "Cannot read properties of undefined (reading 'primary')"
          if (
            id.includes('@ant-design/icons-vue')
            || id.includes('@ant-design/icons-svg')
            || id.includes('@ant-design/colors')
          )
          {
            return 'ant-design-icons'
          }
          // 组件库本体 + 它的内部包（@ant-design/cssinjs 等）
          if (id.includes('ant-design-vue') || id.includes('@ant-design'))
          {
            return 'ant-design'
          }
          // Vue 运行时 + 路由 + 状态管理放一起：
          // 它们版本联动，拆开反而会互相引用，产生更多请求
          if (id.includes('/vue/') || id.includes('vue-router') || id.includes('pinia')
              || id.includes('@vue/'))
          {
            return 'vue-vendor'
          }
          return 'vendor'
        }
      }
    },
    /**
     * 单个 chunk 超过这个大小才警告
     *
     * 默认 500kB。分完包以后 ant-design 那一块约 1.29MB（gzip 393kB）——
     * 这是全量引入整个组件库 + dayjs 的固有体积，不引入按需加载插件就改不掉。
     * 把阈值调到 1400kB，让警告只在真的又涨了的时候才响 ——
     * 一个天天响的警告等于没有警告。
     *
     * 想真正减小它：接 unplugin-vue-components 做按需引入，
     * 只打包实际用到的组件。那是依赖变更，单独做。
     */
    chunkSizeWarningLimit: 1400
  }
})
