<script setup lang="ts">
/**
 * 发布求购信息页
 *
 * 与 Publish.vue 一样，是 ListingForm.vue 的一层薄壳，
 * 但把 type 锁死为 2，并调整了措辞（"预算"而非"价格"、占位符针对求购场景）
 */
import ListingForm from '@/components/ListingForm.vue'
</script>

<template>
  <ListingForm
    :type="2"
    title="发布求购信息"
    description-placeholder="要求：等级、装备、属性；预算范围；能接受的交易方式"
    price-label="预算"
    price-hint="元；填最高预算，留空 = 未定"
    submit-text="发布求购"
  />
</template>
