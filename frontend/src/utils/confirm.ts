import { Modal } from 'ant-design-vue'

/**
 * 二次确认对话框，返回 Promise<boolean>
 *
 * 为什么要封装：
 *   Element Plus 的 ElMessageBox.confirm 在用户点"取消"时让 Promise reject，
 *   所以原来的写法是 `try { await confirm() } catch { return }`。
 *   Ant Design Vue 的 Modal.confirm 不给 Promise —— 它只有 onOk / onCancel 回调，
 *   点取消时既不 resolve 也不 reject。
 *   如果直接把 `await Modal.confirm(...)` 照搬过去，这行会立刻返回（值是 modal 实例，
 *   恒为真值），确认逻辑被彻底跳过 —— 用户点"取消"，删除照样执行。
 *   这是迁移里最容易踩、也最危险的一个坑，所以在这里一次性包成 Promise<boolean>，
 *   让调用方保持 `if (!await confirmDialog(...)) return` 的直觉写法。
 *
 * @param content     正文文字
 * @param options.title        标题
 * @param options.okText       确认按钮文案
 * @param options.cancelText   取消按钮文案
 * @param options.danger       是否是危险操作（确认按钮变红）
 * @param options.okType       确认按钮类型，'primary' | 'danger' | 'default'
 */
export function confirmDialog(
  content: string,
  options: {
    title?: string
    okText?: string
    cancelText?: string
    danger?: boolean
  } = {}
): Promise<boolean>
{
  const { title = '确认', okText = '确定', cancelText = '取消', danger = false } = options

  return new Promise<boolean>((resolve) =>
  {
    Modal.confirm({
      title,
      content,
      okText,
      cancelText,
      // danger 让确认按钮变成红色，视觉上提醒"这一步有后果"
      okType: danger ? 'danger' : 'primary',
      // 点遮罩不关闭：用户可能只是想把对话框挪开看看后面的内容，
      // 一不小心点歪就关掉，等于白问一遍
      maskClosable: false,
      centered: true,
      onOk: () => resolve(true),
      onCancel: () => resolve(false)
    })
  })
}
