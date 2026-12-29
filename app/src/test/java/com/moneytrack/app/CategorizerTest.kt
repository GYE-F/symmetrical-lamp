package com.moneytrack.app

import org.junit.Assert.assertEquals
import org.junit.Test

class CategorizerTest {
    @Test
    fun categorizesCommonExpenses() {
        assertEquals("餐饮", Categorizer.category("瑞幸咖啡 拿铁", false))
        assertEquals("交通", Categorizer.category("地铁出行", false))
        assertEquals("通讯", Categorizer.category("中国移动话费", false))
        assertEquals("其他", Categorizer.category("未知商户", false))
    }

    @Test
    fun categorizesIncome() {
        assertEquals("工资", Categorizer.category("本月工资", true))
        assertEquals("奖金", Categorizer.category("年终奖金", true))
        assertEquals("退款", Categorizer.category("订单退款", true))
        assertEquals("红包", Categorizer.category("微信红包", true))
        assertEquals("其他收入", Categorizer.category("转账收入", true))
    }
}
