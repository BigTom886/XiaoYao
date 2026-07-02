<script setup lang="ts">
/**
 * 发布售卖信息页
 *
 * 只是一层薄壳，把 type=1 传给通用表单组件 ListingForm.vue
 * 所有实际的表单逻辑、校验、提交都在 ListingForm 里
 */
import ListingForm from '@/components/ListingForm.vue'
</script>

<template>
  <ListingForm
    :type="1"
    title="发布售卖信息"
    description-placeholder="装备、属性、交易方式等尽可能详细"
    price-label="价格"
    price-hint="元；留空 = 面议"
    submit-text="立即发布"
  />
</template>
