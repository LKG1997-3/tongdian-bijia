package com.tongdian.bijia.core

import com.tongdian.bijia.core.match.BaseUnit
import com.tongdian.bijia.core.match.UnitNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnitNormalizerTest {

    @Test
    fun `multi pack volume is multiplied`() {
        val m = UnitNormalizer.measure("蒙牛 纯牛奶 250ml×24盒")
        assertNotNull(m)
        assertEquals(BaseUnit.ML, m!!.baseUnit)
        assertEquals(6000.0, m.totalAmount, 0.01)
        assertEquals(24, m.packSize)
    }

    @Test
    fun `star and x multipliers work`() {
        assertEquals(6000.0, UnitNormalizer.measure("水 250ml*24")!!.totalAmount, 0.01)
        assertEquals(3300.0, UnitNormalizer.measure("可乐 330mlx10")!!.totalAmount, 0.01)
    }

    @Test
    fun `kilogram wins over gram`() {
        val m = UnitNormalizer.measure("五常大米 5kg")!!
        assertEquals(BaseUnit.GRAM, m.baseUnit)
        assertEquals(5000.0, m.totalAmount, 0.01)
    }

    @Test
    fun `jin converts to gram`() {
        assertEquals(1000.0, UnitNormalizer.measure("苹果 2斤")!!.totalAmount, 0.01)
    }

    @Test
    fun `piece count`() {
        val m = UnitNormalizer.measure("鲜鸡蛋 30枚")!!
        assertEquals(BaseUnit.PIECE, m.baseUnit)
        assertEquals(30.0, m.totalAmount, 0.01)
    }

    @Test
    fun `pack count does not inflate weight`() {
        // 168g 是整盒净重，6枚只是件数，不能再乘一遍
        val m = UnitNormalizer.measure("好丽友派 168g 6枚")!!
        assertEquals(BaseUnit.GRAM, m.baseUnit)
        assertEquals(168.0, m.totalAmount, 0.01)
    }

    @Test
    fun `unit price per 100g`() {
        val m = UnitNormalizer.measure("徐福记 沙琪玛 160g")!!
        assertEquals(10.0 / 1.6, m.unitPrice(10.0)!!, 0.001)
    }

    @Test
    fun `compat drops for very different sizes`() {
        val small = UnitNormalizer.measure("水 550ml")
        val big = UnitNormalizer.measure("水 1.5L")
        assertTrue(UnitNormalizer.compat(small, big) < 0.3)
        assertEquals(1.0, UnitNormalizer.compat(small, UnitNormalizer.measure("水 550ml")), 0.001)
    }

    @Test
    fun `no unit gives null`() {
        assertEquals(null, UnitNormalizer.measure("手工 现做 三明治"))
    }
}
