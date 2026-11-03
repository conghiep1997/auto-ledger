package com.hipeteam.autoledger.category

import java.text.Normalizer
import java.util.Locale

/** Categorizes already parsed transactions; never guesses amounts, direction or ownership. */
object AutomaticCategories {
    private val marks = Regex("\\p{M}+")
    private val spaces = Regex("\\s+")
    fun normalize(value: String) = spaces.replace(marks.replace(Normalizer.normalize(value,Normalizer.Form.NFD),"")
        .replace('đ','d').replace('Đ','D').lowercase(Locale.ROOT)," ").trim()
    private fun terms(vararg words: String) = words.map { Regex("(?<![a-z0-9])${Regex.escape(it)}(?![a-z0-9])") }
    private val expense = listOf(
        "FOOD" to terms("cafe","coffee","ca phe","restaurant","nha hang","grabfood","shopeefood","befood"),
        "GROCERIES" to terms("sieu thi","supermarket","winmart","co.opmart","coopmart","bach hoa xanh","groceries"),
        "TRANSPORT" to terms("grabcar","grabbike","taxi","xe buyt","bus ticket","parking","gui xe","petrolimex"),
        "SHOPPING" to terms("shopee","lazada","tiki","shopping"),
        "BILLS" to terms("tien dien","tien nuoc","electricity","water bill","internet bill","cuoc internet","cuoc dien thoai"),
        "HOUSING" to terms("tien thue nha","tien thue phong","house rent","apartment rent"),
        "HEALTH" to terms("nha thuoc","pharmacy","benh vien","hospital","phong kham"),
        "EDUCATION" to terms("hoc phi","tuition","school fees"),
        "ENTERTAINMENT" to terms("netflix","spotify","cinema","rap phim"),
        "TRAVEL" to terms("ve may bay","flight ticket","khach san","hotel booking")
    )
    private val salaryTerms = terms("salary","payroll","tra luong","thanh toan luong","chuyen luong","nhan luong","tien luong","tam ung luong")
    private val income = listOf(
        "SALARY" to salaryTerms,
        "BONUS" to terms("tien thuong","annual bonus","performance bonus"),
        "INVESTMENT" to terms("lai tiet kiem","lai tien gui","deposit interest","dividend","co tuc")
    )
    fun isSalaryText(description: String?): Boolean {
        if (description.isNullOrBlank() || description.length > 4096) return false
        val text = normalize(description)
        return salaryTerms.any { it.containsMatchIn(text) }
    }
    fun category(description: String?,type: String): String? {
        if(description.isNullOrBlank() || description.length > 4096) return null
        val options = when(type) { "EXPENSE","REFUND" -> expense; "INCOME" -> income; else -> return null }
        val text = normalize(description)
        return options.filter { (_,patterns) -> patterns.any { it.containsMatchIn(text) } }.map { it.first }.singleOrNull()
    }
}
