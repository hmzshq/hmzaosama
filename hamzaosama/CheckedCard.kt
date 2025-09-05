package com.example.hamzaosama

data class CheckedCard(
    val studentFields: Map<String, String>,
    val fileName: String,
    val rowIndex: Int,
    val checkedAt: String
) 